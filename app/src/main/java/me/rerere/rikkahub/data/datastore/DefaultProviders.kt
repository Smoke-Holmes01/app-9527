package me.rerere.rikkahub.data.datastore

import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.QuotaQuery
import me.rerere.rikkahub.utils.base64Decode
import kotlin.uuid.Uuid

val DEFAULT_AUTO_MODEL_ID = Uuid.parse("b7055fb4-39f9-4042-a88a-0d80ed76cf08")

val DEEPSEEK_PROVIDER_ID = Uuid.parse("f099ad5b-ef03-446d-8e78-7e36787f780b")

internal val SEAN_AI_PROVIDER_ID = Uuid.parse("d8a0f36a-4b57-4d6d-9952-cf63bd2fc4e7")

/** Sean AI 旧内置体验 Key，升级清理存量未配置条目时用于识别未改过的体验配置 */
internal val SEAN_AI_TRIAL_API_KEY = "c2stTmpNTnk1RUtLZFNTWWxNR05hSFhKN1NjczJmZDRLUEREYURmaHpjcmVDa0RhYW5J".base64Decode()

/** 精简前随应用内置的中转/第三方提供商 ID，升级时自动清理未填写个人 Key 的条目 */
internal val LEGACY_REMOVED_BUILTIN_PROVIDER_IDS: Set<Uuid> = setOf(
    Uuid.parse("2a05506f-3a59-450a-a493-33a82bc85a81"), // APIMart
    Uuid.parse("56a94d29-c88b-41c5-8e09-38a7612d6cf8"), // 硅基流动
    Uuid.parse("d6c4d8c6-3f62-4ca9-a6f3-7ade6b15ecc3"), // 月之暗面
    Uuid.parse("d5734028-d39b-4d41-9841-fd648d65440e"), // OpenRouter
    Uuid.parse("386e0f29-8228-4512-affe-8fd8add82d88"), // Vercel AI Gateway
    Uuid.parse("f76cae46-069a-4334-ab8e-224e4979e58c"), // 阿里云百炼
    Uuid.parse("3dfd6f9b-f9d9-417f-80c1-ff8d77184191"), // 火山引擎
    Uuid.parse("3bc40dc1-b11a-46fa-863b-6306971223be"), // 智谱AI开放平台
    Uuid.parse("f4f8870e-82d3-495b-9b64-d58e508b3b2c"), // 阶跃星辰
    Uuid.parse("da93779f-3956-48cc-82ef-67bb482eaaf7"), // 302.AI
    Uuid.parse("ef5d149b-8e34-404b-818c-6ec242e5c3c5"), // 腾讯Hunyuan
    Uuid.parse("ff3cde7e-0f65-43d7-8fb2-6475c99f5990"), // xAI
    Uuid.parse("afbc54ad-807e-4455-9594-7d7a546356ad"), // MaruCode
    Uuid.parse("3de58b04-7ac6-4f25-8880-2e2638aeb1d6"), // STA1N API
    Uuid.parse("66b91691-6ea3-43d5-9cbf-256adf719206"), // 小力孩文游AI
    Uuid.parse("228e2443-f3bb-4222-970c-2c800aff514d"), // 钠API
    SEAN_AI_PROVIDER_ID, // Sean AI
    Uuid.parse("b4deabea-20fb-4101-a74c-65679c7e4754"), // MiniMax
    Uuid.parse("a2bafe83-eaf8-47bf-a8c7-3dd82d89f637"), // MIMO
)

val DEFAULT_PROVIDERS = listOf(
    ProviderSetting.Google(
        id = Uuid.parse("6ab18148-c138-4394-a46f-1cd8c8ceaa6d"),
        name = "Google",
        apiKey = "",
        enabled = true,
        builtIn = true,
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("1eeea727-9ee5-4cae-93e6-6fb01a4d051e"),
        name = "OpenAI",
        baseUrl = "https://api.openai.com/v1",
        apiKey = "",
        enabled = true,
        builtIn = true,
    ),
    ProviderSetting.Claude(
        id = Uuid.parse("c8a1f3e2-4b5d-4c6e-8f7a-1b2c3d4e5f60"),
        name = "Claude",
        baseUrl = "https://api.anthropic.com/v1",
        apiKey = "",
        enabled = true,
        builtIn = true,
    ),
    ProviderSetting.OpenAI(
        id = DEEPSEEK_PROVIDER_ID,
        name = "DeepSeek",
        baseUrl = "https://api.deepseek.com/v1",
        apiKey = "",
        enabled = true,
        builtIn = true,
        quotaQuery = QuotaQuery(
            enabled = true,
            url = "{{baseUrl}}/user/balance",
            resultPath = "balance_infos[0].total_balance",
        ),
    ),
)
