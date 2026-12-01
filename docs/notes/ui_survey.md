# Web UI survey（2026-10-11，用户截图）

收集前逐个网站确认可选模型与 thinking 相关控件，用来修正 `configs.json`。

## claude.ai（付费账号，有 Opus）

- 模型菜单：**Opus 5.5**（默认选中）、**Sonnet 5.5**、**Haiku 5.5**；另有 "More models" 子菜单
- **没有 extended thinking 开关**；取而代之的是模型菜单里的 **Effort**，5 档：**Low / Medium（Recommended，默认）/ High / Extra / Max**（Max 标注 "5.5× or more usage"）。说明文字：更高 effort = 更彻底的回答，但更慢、更耗额度
- 模式：Chat / Cowork（用 Chat）
- 长 prompt 粘贴后自动变成 "PASTED" 附件卡片（内容相同，记录为已知差异）

## chatgpt.com

- 页面顶部只有 **Chat / Work** 切换，**不显示模型名**、没有模型选择器（像是免费账号的默认界面）
- **免费账号**（用户确认）
- 输入框右侧有 **Think** 按钮：单击开启、再单击关闭，没有档位（默认未开启）→ ChatGPT 有可控的 thinking 开/关
- 还有 "Search the web" 等快捷入口（主对比不用）

## gemini.google.com

- 模型菜单（截图时选中的是 **3.1 Pro**）：**3.5 Flash-Lite**（Fastest answers）/ **3.8 Flash**（All-around help）/ **3.1 Pro**（Advanced reasoning）
- 下方有思考档位：**Low** / **Medium** / **High**；切到 3.8 Flash 也能选档位
- 用户的 Gemini 是**付费会员**；截图中的 Pro + Low 是手动切过的
- 三种状态（用户确认）：
  - **未登录**：只能用 Flash-Lite，不能选思考档位（= pilot 当时的状态）
  - **登录后默认**：模型显示 **"Gemini Auto"（Gemini 3 models，自动选模型）**，思考档位默认 **Low**，可改 Medium / High
  - 登录后可手动选 3.5 Flash-Lite / 3.8 Flash / 3.1 Pro

## chat.deepseek.com

- **不显示模型名**、无模型选择器；顶部横幅："Instant, Expert, and Vision—now unified and upgraded"（原来分开的几个模式合并成一个新模型）
- 输入框下有 **DeepThink** 和 **Search** 两个开关按钮（截图时都是未开启）→ DeepSeek 有可控的 thinking 开/关

## meta.ai

- **不显示模型名**；输入框右侧的模式菜单有两项：**Instant**（默认，"Answers right away"）/ **Thinking**（"Reasons longer for better answers"）
- 快捷入口：Try Meta AI / Ask anything / Take action / Create images（不用）
- **实测（10/11）：即使选 Instant，回答上方仍出现 "Show thinking"，右侧面板列出思考步骤（Steps），但不显示思考时长** → llama 的 `thinking: auto` 是正确的；这是"免费产品自动思考"的又一例
- 代码块默认折叠（"350 lines hidden"），复制时用代码块或回答底部的复制按钮，确认复制的是完整内容

## 决定（2026-10-11，用户确认）

| 配置 | 设置 |
|---|---|
| chatgpt | 免费，Think 关 |
| gemini | 登录后手动选 3.8 Flash（不用 Auto，因为它会静默换模型），思考档位 Low |
| llama | meta.ai Instant |
| deepseek / deepseek-think | DeepThink 关 / 开 |
| claude-haiku / sonnet / opus | 5.5，Effort Medium（默认） |
| claude-opus-high | Opus 5.5，Effort High（不用 Max：额度 5.5×） |

→ 9 个配置 × 6 类 × 3 次 = 162 份；EQ3 = Opus Medium vs High + DeepSeek DeepThink 关 vs 开。
