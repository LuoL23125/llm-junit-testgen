# Study 2 收集操作手册（Collection Protocol）

设计理由见 [DESIGN.md](DESIGN.md)。这里只写**每一步怎么做**。所有命令都在 `v2/` 目录下运行。

## 0. 一次性准备

```powershell
python scripts/make_prompts.py     # 生成 prompts/filled/v2/*.txt
python scripts/collect.py plan     # 生成 collection_plan.csv（162 个任务，seed 7945，已打乱）
```

每个平台各做一次：
- **ChatGPT**：Settings → Personalization → Memory 关闭，Custom instructions 清空
- **Gemini**：Gemini Apps Activity / Saved info 关闭
- **Claude**：Settings → 关闭 memory / "search and reference chats"；不使用 Project；用 **Chat**（不是 Cowork）
- **DeepSeek**：Search 始终关闭
- **meta.ai**：保持登录

每个任务都要按 CHECKLIST 那一行的 Setting **重新确认**一次（网页常会记住上一次的选择）：

| 配置 | 要选的设置 |
|---|---|
| `claude-haiku` / `claude-sonnet` / `claude-opus` | 对应模型 5.5，**Effort = Medium** |
| `claude-opus-high` | Opus 5.5，**Effort = High** |
| `gemini` | 手动选 **3.8 Flash**（不要用 Auto），思考档位 **Low** |
| `chatgpt` | **Think 按钮关闭** |
| `deepseek` | **DeepThink 关闭** |
| `deepseek-think` | **DeepThink 打开** |
| `llama` | 模式 **Instant** |

## 1. 每一个任务（循环 162 次）

```powershell
python scripts/collect.py next
```

1. 屏幕上会显示：任务号、run、配置、被测类，**prompt 已自动复制到剪贴板**
2. 在对应网站**新开一个对话**，按提示切到正确的模型 / 开关
3. `Ctrl+V` 粘贴，发送
4. 等回答完成，点回答下方的**复制按钮**（只复制第一个回答）
5. 记下页面上显示的模型名，运行：

```powershell
python scripts/collect.py save --shown "Claude Opus 5.5"
```

脚本会检查剪贴板里是否有 `class XxxTest`，存到 `generated/<config>/<Subject>/run<N>/`，并在 `collection_log.csv` 记一行。

## 1b. 批量模式（推荐：先全部粘贴，最后一次处理）

```powershell
python scripts/collect.py inbox     # 已生成：inbox/ 里 162 个模板文件 + CHECKLIST.md
```

1. 打开 `CHECKLIST.md`，**从上往下**按顺序做（顺序是随机设计的一部分）
2. 每一行：在对应网站新开对话 → 切到表里写的模型/开关 → 打开表里的 prompt 文件，`Ctrl+A`、`Ctrl+C`，粘贴到对话里发送
3. 回答完成后点复制按钮，打开表里的 inbox 文件：
   - 第一行 `model_shown:` 后面填**网页上显示的模型名**；看不到就写 `not shown (ChatGPT free, auto)` 这类固定写法
   - `thinking:` 必填，三选一：
     - `no`：没有任何思考过程（主对比的目标状态）
     - `yes`：按设计调高了思考（只有 `claude-opus-high` 和 `deepseek-think` 两个配置）
     - `auto`：你没开，但网页自己思考了（出现 "Thought for 12s"、可展开的思考过程等）
   - `notes:` 有异常才写（截断、拒答、中途降级……）
   - 把回答粘到 `====` 分隔线**下面**，保存
4. 随时（比如每天收工时）运行一次：

```powershell
python scripts/collect.py ingest
```

它会检查所有填好的文件 → 存进 `generated/` → 写日志 → 在 CHECKLIST.md 里打勾 → 显示进度条。有问题的文件会列出 `PROBLEM:`，改好再 ingest 一次即可。全部完成时会显示 `ALL 162 COLLECTED`。

> 收集时间取 inbox 文件的最后修改时间，所以**粘贴后不要再反复改动旧文件**。

## 1c. inbox 文件填写对照表

| 配置（看 inbox 文件名） | `model_shown:` | `thinking:` 一般填 | 什么时候填别的 |
|---|---|---|---|
| `claude-haiku` | `Claude Haiku 5.5, Effort Medium` | `no` | 出现 "Thought for…" → `auto` |
| `claude-sonnet` | `Claude Sonnet 5.5, Effort Medium` | `no` | 出现 "Thought for…" → `auto` |
| `claude-opus` | `Claude Opus 5.5, Effort Medium` | `no` | 出现 "Thought for…" → `auto` |
| `claude-opus-high` | `Claude Opus 5.5, Effort High` | `yes` | 一律 `yes` |
| `gemini` | `Gemini 3.8 Flash, Low` | `no` | 显示思考过程 → `auto` |
| `chatgpt` | `not shown (ChatGPT free)` | `no` | 出现 "Thought for…" → `auto` |
| `deepseek` | `not shown (DeepSeek)` | `no` | 一般不会自己思考 |
| `deepseek-think` | `not shown (DeepSeek, DeepThink on)` | `yes` | 一律 `yes` |
| `llama` | `not shown (Meta AI, Instant)` | `no` | 显示思考过程 → `auto` |

`model_shown` 填**网页实际显示的**（上表是正常情况下应看到的）；与表不一致就先检查设置。`notes` 平时留空；有 "Thought for 16s" 记 `thought 16s`，另有 `truncated` / `refused` / `limit reached, switched model` 等。

## 2. 规则（不能违反）

| ✅ 要做 | ❌ 不要做 |
|---|---|
| 每次新对话 | 在同一对话里接着问 |
| 只用第一个回答 | regenerate、追问、让它修 bug |
| 原样保存 | 手动改代码（哪怕只差一个 import） |
| 记录 UI 显示的模型名 | 凭记忆填模型名 |
| 异常情况写进 `--notes`（被截断、拒答、中途降级、输出多个类） | 悄悄重做 |

## 3. 出错了怎么办

- **粘错 prompt / 选错模型 / 开着 thinking**：

  ```powershell
  python scripts/collect.py invalidate T042 --reason "thinking was on"
  ```

  文件移到 `invalid/`，日志里留记录，任务重新排到队首。

- **回答被截断**（输出太长）：照样保存，`--notes "truncated"`。这是模型行为的一部分，不重做。
- **达到用量上限**（Opus 尤其可能）：停下，换下一个平台的任务不行——顺序是随机设计的一部分。等额度恢复再继续，在 notes 里写明间隔。

## 4. 进度与评估

```powershell
python scripts/collect.py status          # 每个配置完成了多少
python scripts/evaluate.py                # 全部评估（约 1–1.5 分钟/份）
python scripts/evaluate.py --only gemini  # 只评估一个配置
python scripts/analyze.py                 # 汇总统计 + 出图
```

建议节奏：每天 ~20 个任务，7 天内完成（设计要求的时间窗口）。
