package me.rerere.rikkahub.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ProviderSetting
import me.rerere.rikkahub.ui.theme.CustomTheme
import me.rerere.search.SearchServiceOptions
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.rules.Timeout
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.uuid.Uuid

class SettingsStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    // 这些测试靠卡住读写来排时序，出问题时表现为一直挂着
    @get:Rule
    val timeout: Timeout = Timeout.seconds(30)

    private var opened: OpenedStore? = null

    @After
    fun tearDown() {
        runBlocking { opened?.close() }
    }

    // 同一个文件同一时间只能有一个 DataStore，重新打开前先关掉上一个
    private suspend fun open(loadGate: CompletableDeferred<Unit>? = null): OpenedStore {
        opened?.close()
        return OpenedStore(File(temp.root, "settings.preferences_pb"), loadGate).also { opened = it }
    }

    private suspend fun reopened(): Settings = open().store.awaitLoaded()

    @Test
    fun `typing faster than the disk can write loses no keystroke`() = runBlocking {
        val opened = open()
        val store = opened.store
        store.update { it.copy(titlePrompt = "") }
        opened.disk.writeDelayMillis = 20

        val typing = "hello world".map { char ->
            // 和输入框一样：在当前显示的值后面追加，不等上一次写盘
            val shown = store.settingsFlow.value.titlePrompt
            launch(start = CoroutineStart.UNDISPATCHED) {
                store.update { it.copy(titlePrompt = shown + char) }
            }.also { delay(5) }
        }
        typing.joinAll()

        assertEquals("hello world", store.settingsFlow.value.titlePrompt)
        assertEquals("hello world", reopened().titlePrompt)
    }

    @Test
    fun `resetting an oversized stored field shrinks it on disk and keeps the rest`() = runBlocking {
        val store = open().store
        val big = CustomTheme(id = "big", name = "x".repeat(200_000))
        store.update { it.copy(customThemes = listOf(big), titlePrompt = "kept") }
        val (key, chars) = store.largeStoredFieldsFlow(minChars = 100_000).first().single()
        assertEquals(SettingsStore.CUSTOM_THEMES.name, key)
        assertTrue(chars >= 200_000)

        // 和安全模式一样：重启后的第一次写入就是清理
        val restarted = open().store
        restarted.resetStoredField(key)

        assertEquals(emptyList<CustomTheme>(), restarted.settingsFlow.value.customThemes)
        assertEquals(emptyList<Pair<String, Int>>(), restarted.largeStoredFieldsFlow(minChars = 100_000).first())
        val reloaded = reopened()
        assertEquals(emptyList<CustomTheme>(), reloaded.customThemes)
        assertEquals("kept", reloaded.titlePrompt)
    }

    @Test
    fun `concurrent updates are all applied`() = runBlocking {
        val store = open().store
        store.update { it.copy(displaySetting = it.displaySetting.copy(pasteLongTextThreshold = 0)) }

        (1..8).map {
            launch(Dispatchers.Default) {
                repeat(50) {
                    store.update {
                        it.copy(displaySetting = it.displaySetting.copy(pasteLongTextThreshold = it.displaySetting.pasteLongTextThreshold + 1))
                    }
                }
            }
        }.joinAll()

        assertEquals(400, store.settingsFlow.value.displaySetting.pasteLongTextThreshold)
        assertEquals(400, reopened().displaySetting.pasteLongTextThreshold)
    }

    @Test
    fun `changes made during a slow write are flushed in a single write`() = runBlocking {
        val opened = open()
        val store = opened.store
        store.awaitLoaded()
        val gate = CompletableDeferred<Unit>()
        opened.disk.writeGate = gate

        val first = launch(start = CoroutineStart.UNDISPATCHED) {
            store.update { it.copy(displaySetting = it.displaySetting.copy(pasteLongTextThreshold = 9001)) }
        }
        while (opened.disk.writes.get() == 0) delay(1)
        val rest = (9002..9050).map { threshold ->
            launch(start = CoroutineStart.UNDISPATCHED) {
                store.update { it.copy(displaySetting = it.displaySetting.copy(pasteLongTextThreshold = threshold)) }
            }
        }
        gate.complete(Unit)
        (rest + first).joinAll()

        assertEquals(2, opened.disk.writes.get())
        assertEquals(9050, store.settingsFlow.value.displaySetting.pasteLongTextThreshold)
        assertEquals(9050, reopened().displaySetting.pasteLongTextThreshold)
    }

    @Test
    fun `fields that did not change are not rewritten`() = runBlocking {
        val opened = open()
        val store = opened.store
        store.update { it.copy(titlePrompt = "first") }
        // 绕过 store 直接改盘上的值：之后的写入如果把没变的字段也重写一遍，它就会被内存里的值盖回去
        opened.disk.edit { it[SettingsStore.OCR_PROMPT] = "on disk" }

        store.update { it.copy(titlePrompt = "second") }

        val stored = opened.disk.data.first()
        assertEquals("second", stored[SettingsStore.TITLE_PROMPT])
        assertEquals("on disk", stored[SettingsStore.OCR_PROMPT])
    }

    @Test
    fun `values repaired while loading are written back by the next update`() = runBlocking {
        // 盘上留着一个越界的下标，读盘时会被收回 0。它必须跟着下一次写入落盘，
        // 否则以后搜索服务变多、这个下标重新落在范围内时，重启后选中的服务会悄悄变掉
        open().disk.edit { it[SettingsStore.SEARCH_SELECTED] = 3 }
        val opened = open()
        val store = opened.store
        assertEquals(0, store.awaitLoaded().searchServiceSelected)

        store.update { it.copy(titlePrompt = "anything") }

        assertEquals(0, opened.disk.data.first()[SettingsStore.SEARCH_SELECTED])
    }

    @Test
    fun `objects that an update did not touch keep their identity`() = runBlocking {
        val store = open().store
        val before = store.awaitLoaded()

        store.update { it.copy(titlePrompt = "anything") }

        val after = store.settingsFlow.value
        assertSame(before.providers, after.providers)
        assertSame(before.assistants, after.assistants)
    }

    @Test
    fun `update issued before settings are loaded is applied on top of the stored settings`() = runBlocking {
        open().store.update { it.copy(titlePrompt = "custom") }

        val gate = CompletableDeferred<Unit>()
        val store = open(loadGate = gate).store
        val assistantId = DEFAULT_ASSISTANTS.last().id
        val update = launch(start = CoroutineStart.UNDISPATCHED) { store.selectAssistant(assistantId) }
        val loadedBeforeGate = !store.settingsFlow.value.init
        gate.complete(Unit)
        update.join()

        assertFalse(loadedBeforeGate)
        assertEquals("custom", store.settingsFlow.value.titlePrompt)
        assertEquals(assistantId, store.settingsFlow.value.assistantId)
        val stored = reopened()
        assertEquals("custom", stored.titlePrompt)
        assertEquals(assistantId, stored.assistantId)
    }

    @Test
    fun `first launch offers the four default built-in providers`() = runBlocking {
        val store = open().store

        assertEquals(
            listOf("Google", "OpenAI", "Claude", "DeepSeek"),
            store.awaitLoaded().providers.map { it.name },
        )
    }

    @Test
    fun `legacy removed built-in providers are pruned when unconfigured or trial, and kept as custom when configured`() = runBlocking {
        val unusedLegacyId = LEGACY_REMOVED_BUILTIN_PROVIDER_IDS.first { it != SEAN_AI_PROVIDER_ID }
        val configuredKeyLegacyId = LEGACY_REMOVED_BUILTIN_PROVIDER_IDS.last { it != SEAN_AI_PROVIDER_ID && it != unusedLegacyId }
        val configuredModelLegacyId = LEGACY_REMOVED_BUILTIN_PROVIDER_IDS.first {
            it != SEAN_AI_PROVIDER_ID && it != unusedLegacyId && it != configuredKeyLegacyId
        }
        val legacyProviders = listOf(
            ProviderSetting.OpenAI(id = unusedLegacyId, name = "Unused", builtIn = true),
            ProviderSetting.OpenAI(
                id = SEAN_AI_PROVIDER_ID,
                name = "Sean AI",
                apiKey = SEAN_AI_TRIAL_API_KEY,
                models = listOf(Model(modelId = "trial", displayName = "Trial")),
                builtIn = true,
            ),
            ProviderSetting.OpenAI(
                id = configuredKeyLegacyId,
                name = "Configured Key",
                apiKey = "sk-user",
                builtIn = true,
            ),
            ProviderSetting.OpenAI(
                id = configuredModelLegacyId,
                name = "Configured Model",
                models = listOf(Model(modelId = "custom", displayName = "Custom")),
                builtIn = true,
            ),
        )

        val normalized = Settings(providers = legacyProviders).withBuiltInDefaults()
        val byId = normalized.providers.associateBy { it.id }

        assertFalse(unusedLegacyId in byId)
        assertFalse(SEAN_AI_PROVIDER_ID in byId)
        assertEquals(false, byId[configuredKeyLegacyId]?.builtIn)
        assertEquals("sk-user", (byId[configuredKeyLegacyId] as? ProviderSetting.OpenAI)?.apiKey)
        assertEquals(false, byId[configuredModelLegacyId]?.builtIn)
        assertEquals(DEFAULT_PROVIDERS.map { it.id }.toSet(), DEFAULT_PROVIDERS.map { it.id }.intersect(byId.keys))
    }

    @Test
    fun `a deleted built-in assistant stays deleted and the selection moves to a remaining one`() = runBlocking {
        val store = open().store
        val (removed, kept) = DEFAULT_ASSISTANTS
        store.awaitLoaded()
        store.selectAssistant(removed.id)

        store.update { settings -> settings.copy(assistants = settings.assistants.filter { it.id != removed.id }) }

        assertEquals(kept.id, store.settingsFlow.value.assistantId)
        val stored = reopened()
        assertEquals(listOf(kept.id), stored.assistants.map { it.id })
        assertEquals(kept.id, stored.assistantId)
    }

    @Test
    fun `removing every assistant brings back the built-in ones`() = runBlocking {
        val store = open().store
        store.awaitLoaded()

        store.update { it.copy(assistants = emptyList()) }

        assertEquals(DEFAULT_ASSISTANTS.map { it.id }, store.settingsFlow.value.assistants.map { it.id })
    }

    @Test
    fun `settings are normalized as soon as they are updated`() = runBlocking {
        val store = open().store

        store.update {
            it.copy(providers = emptyList(), favoriteModels = listOf(Uuid.random()), searchServiceSelected = 5)
        }

        val settings = store.settingsFlow.value
        assertEquals(DEFAULT_PROVIDERS.map { it.id }, settings.providers.map { it.id })
        assertEquals(emptyList<Uuid>(), settings.favoriteModels)
        assertEquals(0, settings.searchServiceSelected)
    }

    @Test
    fun `change is still written when its caller is cancelled`() = runBlocking {
        val opened = open()
        val store = opened.store
        store.awaitLoaded()
        val gate = CompletableDeferred<Unit>()
        opened.disk.writeGate = gate

        // 页面关闭时 viewModelScope 里还没写完的修改
        val update = launch(start = CoroutineStart.UNDISPATCHED) { store.update { it.copy(titlePrompt = "kept") } }
        update.cancel()
        gate.complete(Unit)
        update.join()

        assertEquals("kept", reopened().titlePrompt)
    }

    @Test
    fun `legacy RikkaHub search service is removed and falls back to default`() {
        @Suppress("DEPRECATION")
        val legacyOnly = Settings(
            searchServices = listOf(SearchServiceOptions.RikkaHubOptions(apiKey = "old")),
            searchServiceSelected = 0,
        ).normalized()

        assertEquals(1, legacyOnly.searchServices.size)
        assertTrue(legacyOnly.searchServices.single() is SearchServiceOptions.BingLocalOptions)
        assertEquals(0, legacyOnly.searchServiceSelected)

        @Suppress("DEPRECATION")
        val mixed = Settings(
            searchServices = listOf(
                SearchServiceOptions.BingLocalOptions(),
                SearchServiceOptions.RikkaHubOptions(apiKey = "old"),
            ),
            searchServiceSelected = 1,
        ).normalized()

        assertEquals(1, mixed.searchServices.size)
        assertTrue(mixed.searchServices.single() is SearchServiceOptions.BingLocalOptions)
        assertEquals(0, mixed.searchServiceSelected)
    }
}

private class OpenedStore(file: File, loadGate: CompletableDeferred<Unit>?) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val disk = GatedDataStore(PreferenceDataStoreFactory.create(scope = scope) { file }, loadGate)
    val store = SettingsStore(disk, scope)

    suspend fun close() = scope.coroutineContext.job.cancelAndJoin()
}

// 可以卡住或拖慢读写的磁盘，用来确定地制造「内存已经改了、盘还没写完」的时刻
private class GatedDataStore(
    private val delegate: DataStore<Preferences>,
    private val loadGate: CompletableDeferred<Unit>?,
) : DataStore<Preferences> {
    val writes = AtomicInteger()

    @Volatile
    var writeGate: CompletableDeferred<Unit>? = null

    @Volatile
    var writeDelayMillis = 0L

    override val data: Flow<Preferences> = flow {
        loadGate?.await()
        emitAll(delegate.data)
    }

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        writes.incrementAndGet()
        writeGate?.await()
        delay(writeDelayMillis)
        return delegate.updateData(transform)
    }
}
