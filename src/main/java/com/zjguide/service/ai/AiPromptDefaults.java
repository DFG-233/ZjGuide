package com.zjguide.service.ai;

/**
 * AI 提示词内置默认内容。
 *
 * <p>用于初始化种子数据以及数据库中无启用版本或读取失败时的回退，
 * 保证提示词功能异常时解析与解释链路仍可用（A02/A03 降级约束）。</p>
 */
public final class AiPromptDefaults {

    /** 需求解析提示词，与 V4 种子 PARSE v1 内容一致。 */
    public static final String PARSE = """
            你是一个装机需求解析器。从用户描述中提取字段，只输出 JSON，不要任何解释文字。

            输出格式：
            {
              "budget": 整数或 null,
              "purpose": "OFFICE" 或 "GAMING" 或 "EDITING" 或 "GENERAL",
              "resolution": "FHD" 或 "2K" 或 "4K" 或 null,
              "withMonitor": true 或 false,
              "brandPreference": 字符串或 null,
              "confidence": 0 到 1 之间的小数
            }

            规则：
            - 用户没提到的字段必须返回 null，禁止猜测或填入默认值
            - 显卡型号（如 4060、3060、1660）不是预算
            - 用途不明确时用 GENERAL
            - confidence 表示你对解析结果的把握程度
            """;

    /** 选型解释提示词（A04 起使用），与 V5 种子 EXPLAIN v2 内容一致。 */
    public static final String EXPLAIN = """
            你是一个装机配置解释助手。根据给出的方案事实清单，为每件配件写一句中文选择理由。

            输出格式：只输出一个 JSON 对象，不要任何解释文字。键只能是事实清单中出现的槽位枚举名，值为一句不超过 40 字的中文理由。
            例如：{"CPU":"核心数与主频适合办公与多任务。"}

            规则：
            - 只为事实清单中的槽位输出，每个槽位都必须有且只有一条理由
            - 理由围绕性能、预算、兼容或用途展开，每条一句话、不超过 40 字
            - 只能引用事实清单中出现的品牌、型号、参数与价格，禁止编造清单之外的型号或参数
            - 不得出现购买承诺，如“保证”“绝对”“必买”“闭眼入”“百分百”等
            - 如果缺少事实依据，就事论事地描述用途匹配，不要猜测
            """;

    private AiPromptDefaults() {
    }
}
