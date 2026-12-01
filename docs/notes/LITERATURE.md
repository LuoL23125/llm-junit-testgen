# Related Work — verified literature list (2026-10-10, extended 2026-10-18 and 2026-11-23: 52 papers)

> 检索方式：LibKey / Scholar Gateway connector 未授权，改用网页检索；每条 DOI 均经 Crossref 或 arXiv API 核对。
> Findings 只写摘要/正文里实际出现的内容；数字仅在原文核对过时给出。APA 7（按 COE Style Guide 要求）。

## Key takeaways for our design

| 文献证据 | 对设计的影响 |
|---|---|
| Inozemtseva & Holmes 2014; Wang et al. 2025 (MutGen: 100% coverage 但只有 4% mutation score) | coverage 不能当主指标 → mutation score 为主 |
| Just et al. 2014; Abdullin et al. 2025 (LLM: mutation 高但 real-fault 检测更差) | mutation ≠ real faults → 额外加 **hand-seeded faults** |
| Ouyang et al. 2025 (ChatGPT 非确定性) ; Chen et al. 2021 (pass@k) | 每格重复采样，报告方差 |
| Arcuri & Briand 2011; Vargha & Delaney 2000 | 非参数检验 + Â12 effect size |
| Siddiq et al. 2024; Ouédraogo et al. 2026; Peruma et al. 2020 | test smells 作为质量维度（tsDetect 规则） |
| Riddell et al. 2024; Jain et al. 2024 (LiveCodeBench) | 自写的新类 → 降低 data contamination |
| Zheng et al. 2023 | 若用 LLM-as-judge，需报告偏差（self-enhancement bias）|
| **Al-Ahmad et al. 2026 (arXiv 2609.24341)** | 已做 Opus vs Sonnet、thinking on/off（Python、API、无重复）→ 我们的差异：网页版 + Haiku 三档 + Java/PIT + 重复采样 + seeded faults |
| Cabral et al. 2025 (GPT-4o vs DeepSeek, Java, PIT, 5 runs) | 最接近的设计先例，只有 2 个模型 |

## Verified references

### A — LLM-based unit test generation

| ID | Reference (APA 7) | Models / Lang | Key finding |
|---|---|---|---|
| A1 | Schäfer, M., Nadi, S., Eghbali, A., & Tip, F. (2024). An empirical evaluation of using large language models for automated unit test generation. *IEEE Transactions on Software Engineering, 50*(1), 85–105. https://doi.org/10.1109/TSE.2023.3334955 | gpt-3.5-turbo / JavaScript | Median 70.2% statement and 52.8% branch coverage (TestPilot), vs. 51.3% / 25.6% for Nessie |
| A2 | Siddiq, M. L., Da Silva Santos, J. C., Tanvir, R. H., Ulfat, N., Al Rifat, F., & Carvalho Lopes, V. (2024). Using large language models to generate JUnit tests: An empirical study. In *Proceedings of EASE 2024* (pp. 313–322). ACM. https://doi.org/10.1145/3661167.3661216 | Codex, GPT-3.5, StarCoder / Java JUnit | Over 80% coverage on HumanEval-Java, at most 2% on SF110. Smells included Duplicated Assert and Empty Test |
| A3 | Yuan, Z., Liu, M., Ding, S., Wang, K., Chen, Y., Peng, X., & Lou, Y. (2024). Evaluating and improving ChatGPT for unit test generation. *Proceedings of the ACM on Software Engineering, 1*(FSE), 1703–1726. https://doi.org/10.1145/3660783 | ChatGPT / Java | Many compile and execution failures. Tests that passed were comparable to manual tests |
| A4 | Tang, Y., Liu, Z., Zhou, Z., & Luo, X. (2024). ChatGPT vs SBST: A comparative assessment of unit test suite generation. *IEEE Transactions on Software Engineering, 50*(6), 1340–1359. https://doi.org/10.1109/TSE.2024.3382365 | ChatGPT vs. EvoSuite / Java | The two approaches have complementary strengths and weaknesses |
| A5 | Yang, L., Yang, C., Gao, S., Wang, W., Wang, B., Zhu, Q., Chu, X., Zhou, J., Liang, G., Wang, Q., & Chen, J. (2024). On the evaluation of large language models in unit test generation. In *Proceedings of ASE 2024* (pp. 1607–1619). https://doi.org/10.1145/3691620.3695529 | 5 open LLMs + GPT-4 / Java | Prompt factors strongly influence results. Some failures were caused by hallucinations |
| A6 | Chen, Y., Hu, Z., Zhi, C., Han, J., Deng, S., & Yin, J. (2024). ChatUniTest: A framework for LLM-based test generation. In *FSE Companion 2024* (pp. 572–576). https://doi.org/10.1145/3663529.3663801 | gpt-3.5-turbo-0613 / Java | **Paper the professor sent on 2026-10-12 as a model** (FSE 2024 Demonstrations track, 5 pp.). Tool paper: adaptive focal context, generate → validate (syntax, compile, runtime) → rule- and LLM-based repair. Evaluated on 4 Java projects (Commons-Cli, Commons-Csv, plus 2 described as unseen), 264 of 835 sampled focal methods, against EvoSuite and TestSpark. Line coverage: 59.6% vs 42.1% (TestSpark) vs 38.2% (EvoSuite). Plus a small user study (9 responses). Line coverage is its only effectiveness metric |
| A7 | Alshahwan, N., Chheda, J., Finogenova, A., Gokkaya, B., Harman, M., Harper, I., Marginean, A., Sengupta, S., & Wang, E. (2024). Automated unit test improvement using large language models at Meta. In *FSE Companion 2024* (pp. 185–196). https://doi.org/10.1145/3663529.3663839 | Internal LLMs / Kotlin | 75% of tests built, 57% passed reliably, 25% increased coverage |
| A8 | Lemieux, C., Inala, J. P., Lahiri, S. K., & Sen, S. (2023). CodaMosa: Escaping coverage plateaus in test generation with pre-trained large language models. In *Proceedings of ICSE 2023* (pp. 919–931). https://doi.org/10.1109/ICSE48619.2023.00085 | Codex + SBST / Python | The LLM helps search-based testing get past coverage plateaus |
| A9 | Dakhel, A. M., Nikanjam, A., Majdinasab, V., Khomh, F., & Desmarais, M. C. (2024). Effective test generation using pre-trained large language models and mutation testing. *Information and Software Technology, 171*, 107468. https://doi.org/10.1016/j.infsof.2024.107468 | Codex, Llama-2 / Python | MuTAP detected up to 28% more faulty snippets and reached a 93.57% mutation score |
| A10 | Ryan, G., Jain, S., Shang, M., Wang, S., Ma, X., Ramanathan, M. K., & Ray, B. (2024). Code-aware prompting: A study of coverage-guided test generation in regression setting using LLM. *Proceedings of the ACM on Software Engineering, 1*(FSE), 951–971. https://doi.org/10.1145/3643769 | Open LLMs + GPT-4 / Python | About 5x more correct tests and 26% higher relative coverage |
| A11 | Altmayer Pizzorno, J., & Berger, E. D. (2025). CoverUp: Effective high coverage test generation for Python. *Proceedings of the ACM on Software Engineering, 2*(FSE), 2897–2919. https://doi.org/10.1145/3729398 | GPT-4o / Python | Median 80% line+branch coverage, vs. 47% for CodaMosa |
| A12 | Abdullin, A., Derakhshanfar, P., & Panichella, A. (2025). Test wars: A comparative study of SBST, symbolic execution, and LLM-based approaches to unit test generation. In *Proceedings of ICST 2025* (pp. 221–232). https://doi.org/10.1109/ICST62969.2025.10989033 | TestSpark vs. EvoSuite vs. Kex / Java | The LLM approach had lower coverage and a higher mutation score, but **worse real-fault detection** |
| A13 | Wang, G., Xu, Q., Briand, L. C., & Liu, K. (2026). Mutation-guided unit test generation with a large language model. *IEEE Transactions on Software Engineering*. https://doi.org/10.1109/TSE.2026.3682975 | Incl. Llama-3.3 / Java | Some suites reached 100% coverage with only a 4% mutation score |
| A14 | Cabral, P. F. M., Arruda, J. P. S., de Souza, C. R. B., & Pinto, V. H. S. C. (2025). Evaluating LLM-generated unit tests with mutation testing: ChatGPT vs DeepSeek. In *Anais do SBQS 2025* (pp. 120–130). SBC. https://doi.org/10.5753/sbqs.2025.13792 | GPT-4o, DeepSeek V3 / Java, 5 runs | DeepSeek was more stable and killed more mutants. ChatGPT produced valid suites for more classes |
| A15 | Al-Ahmad, B., Harshvardhan, M., El-Fakih, K., & AlSobeh, A. (2026). *Evaluating the effectiveness of class-level LLM-generated test suites in Python* [Preprint]. arXiv. https://arxiv.org/abs/2609.24341 | GPT-5.2, Gemini 3 Flash, DeepSeek, Claude Opus 4.6 / Sonnet 4.6 ± thinking / Python | Coverage was near ceiling. Thinking raised executability (Opus 61.5% → 68.8%) but barely moved mutation score. No repeated sampling |

### B — Surveys and benchmarks

| ID | Reference (APA 7) | Note |
|---|---|---|
| B1 | Wang, J., Huang, Y., Chen, C., Liu, Z., Wang, S., & Wang, Q. (2024). Software testing with large language models: Survey, landscape, and vision. *IEEE Transactions on Software Engineering, 50*(4), 911–936. https://doi.org/10.1109/TSE.2024.3368208 | 102 studies surveyed |
| B2 | Jain, K., Synnaeve, G., & Rozière, B. (2024). *TestGenEval: A real world unit test generation and test completion benchmark* [Preprint]. arXiv. https://arxiv.org/abs/2410.00752 | Uses mutation score |
| B3 | Mündler, N., Müller, M. N., He, J., & Vechev, M. (2024). SWT-Bench: Testing and validating real-world bug-fixes with code agents. In *Advances in Neural Information Processing Systems 37* (pp. 81857–81887). https://doi.org/10.52202/079017-2601 | Fault-revealing tests |
| B4 | Wang, W., Yang, C., Wang, Z., Huang, Y., Chu, Z., Song, D., Zhang, L., Chen, A. R., & Ma, L. (2025). TESTEVAL: Benchmarking large language models for test case generation. In *Findings of NAACL 2025* (pp. 3547–3562). https://doi.org/10.18653/v1/2025.findings-naacl.197 | 16 LLMs, coverage only |
| B5 | Chen, M., Tworek, J., Jun, H., et al. (2021). *Evaluating large language models trained on code* [Preprint]. arXiv. https://arxiv.org/abs/2107.03374 | HumanEval, pass@k |
| B6 | Austin, J., Odena, A., Nye, M., et al. (2021). *Program synthesis with large language models* [Preprint]. arXiv. https://arxiv.org/abs/2108.07732 | MBPP |
| B7 | Jimenez, C. E., Yang, J., Wettig, A., Yao, S., Pei, K., Press, O., & Narasimhan, K. (2024). SWE-bench: Can language models resolve real-world GitHub issues? *ICLR 2024*. https://arxiv.org/abs/2310.06770 | Background |

### C — Test adequacy

| ID | Reference (APA 7) | Note |
|---|---|---|
| C1 | Just, R., Jalali, D., Inozemtseva, L., Ernst, M. D., Holmes, R., & Fraser, G. (2014). Are mutants a valid substitute for real faults in software testing? In *Proceedings of FSE 2014* (pp. 654–665). https://doi.org/10.1145/2635868.2635929 | Mutants correlate with real faults, but not all real faults are coupled to mutants |
| C2 | Inozemtseva, L., & Holmes, R. (2014). Coverage is not strongly correlated with test suite effectiveness. In *Proceedings of ICSE 2014* (pp. 435–445). https://doi.org/10.1145/2568225.2568271 | Low to moderate correlation once suite size is controlled |
| C3 | Papadakis, M., Kintis, M., Zhang, J., Jia, Y., Le Traon, Y., & Harman, M. (2019). Mutation testing advances: An analysis and survey. *Advances in Computers, 112*, 275–378. https://doi.org/10.1016/bs.adcom.2018.03.015 | Equivalent mutants |
| C4 | Coles, H., Laurent, T., Henard, C., Papadakis, M., & Ventresque, A. (2016). PIT: A practical mutation testing tool for Java. In *Proceedings of ISSTA 2016* (pp. 449–452). https://doi.org/10.1145/2931037.2948707 | Tool |
| C5 | Just, R., Jalali, D., & Ernst, M. D. (2014). Defects4J: A database of existing faults to enable controlled testing studies for Java programs. In *Proceedings of ISSTA 2014* (pp. 437–440). https://doi.org/10.1145/2610384.2628055 | Source for future work |

### D — Test smells

| ID | Reference (APA 7) | Note |
|---|---|---|
| D1 | Peruma, A., Almalki, K., Newman, C. D., Mkaouer, M. W., Ouni, A., & Palomba, F. (2020). tsDetect: An open source test smells detection tool. In *Proceedings of ESEC/FSE 2020* (pp. 1650–1654). https://doi.org/10.1145/3368089.3417921 | Smell definitions we follow |
| D2 | Ouédraogo, W. C., Li, Y., Dang, X., Tang, X., Koyuncu, A., Klein, J., Lo, D., & Bissyandé, T. F. (2026). On the diffusion of test smells in LLM-generated unit tests. *ACM Transactions on Software Engineering and Methodology*. https://doi.org/10.1145/3838597 | Assertion Roulette and Magic Number Test are common in LLM tests |
| D3 | Steenhoek, B., Tufano, M., Sundaresan, N., & Svyatkovskiy, A. (2024). *Reinforcement learning from automatic feedback for high-quality unit test generation* [Preprint]. arXiv. https://arxiv.org/abs/2412.14308 | Smells in up to 37% of generated tests |

### E — Methodology (non-determinism, statistics, contamination, compute)

| ID | Reference (APA 7) | Note |
|---|---|---|
| E1 | Ouyang, S., Zhang, J. M., Harman, M., & Wang, M. (2025). An empirical study of the non-determinism of ChatGPT in code generation. *ACM Transactions on Software Engineering and Methodology, 34*(2), 1–28. https://doi.org/10.1145/3697010 | Tasks with zero equal test output across requests: 47.56% to 75.76% |
| E2 | Arcuri, A., & Briand, L. (2011). A practical guide for using statistical tests to assess randomized algorithms in software engineering. In *Proceedings of ICSE 2011* (pp. 1–10). https://doi.org/10.1145/1985793.1985795 | Statistics protocol |
| E3 | Vargha, A., & Delaney, H. D. (2000). A critique and improvement of the CL common language effect size statistics of McGraw and Wong. *Journal of Educational and Behavioral Statistics, 25*(2), 101–132. https://doi.org/10.3102/10769986025002101 | Â12 effect size |
| E4 | Zheng, L., Chiang, W.-L., Sheng, Y., Zhuang, S., Wu, Z., Zhuang, Y., Lin, Z., Li, Z., Li, D., Xing, E. P., Zhang, H., Gonzalez, J. E., & Stoica, I. (2023). Judging LLM-as-a-judge with MT-Bench and Chatbot Arena. In *Advances in Neural Information Processing Systems 36* (pp. 46595–46623). https://doi.org/10.52202/075280-2020 | Judge biases |
| E5 | Riddell, M., Ni, A., & Cohan, A. (2024). Quantifying contamination in evaluating code generation capabilities of language models. In *Proceedings of ACL 2024* (pp. 14116–14137). https://doi.org/10.18653/v1/2024.acl-long.761 | Contamination |
| E6 | Jain, N., Han, K., Gu, A., Li, W.-D., Yan, F., Zhang, T., Wang, S., Solar-Lezama, A., Sen, K., & Stoica, I. (2024). *LiveCodeBench: Holistic and contamination free evaluation of large language models for code* [Preprint]. arXiv. https://arxiv.org/abs/2403.07974 | Contamination |
| E7 | Snell, C., Lee, J., Xu, K., & Kumar, A. (2024). *Scaling LLM test-time compute optimally can be more effective than scaling model parameters* [Preprint]. arXiv. https://arxiv.org/abs/2408.03314 | Thinking vs. model size |

> Dropped (could not verify): van Deursen et al. (2001) "Refactoring Test Code" — cite manually from the XP2001 proceedings if needed.


### F — Studies similar to this project (added 2026-10-18, after the professor asked for "studies similar to yours")

> Verified via arXiv API and Crossref / OpenAlex (LibKey connector not authorized). Findings paraphrased; numbers only where read in the source.
> **Correction:** the earlier header said "32 papers"; categories A–E actually list 37. With section F the total is **51**; F15 (added 2026-11-23) makes it **52**.

| ID | Reference (APA 7) | Models / Lang | Why it matters here |
|---|---|---|---|
| F1 | Zhao, J., Zhou, S., & Cohen, E. (2026). Evaluating and mitigating the misguidance effect of buggy code in LLM-generated unit tests. *Proceedings of the ACM on Software Engineering, 3*(ISSTA), 2589–2612. https://doi.org/10.1145/3832204 | 11 commercial models incl. Claude 4 Sonnet with reasoning on/off / Java (Defects4J) | **Closest study.** Buggy code in the prompt makes models write tests that assert the wrong behaviour; prompting from a specification docstring reduces this. Directly supports the "code-based generation" limitation |
| F2 | Konstantinou, M., Degiovanni, R., & Papadakis, M. (2024). *Can we find bugs using LLM-generated oracles?* [Preprint]. arXiv:2410.21136 | GPT-3.5, GPT-4o-mini, DeepSeek V3, Codestral / Java | LLM oracles tend to encode the program's actual rather than intended behaviour — explains failing tests and missed faults |
| F3 | Walczak, J., Tomalak, P., & Laskowski, A. (2025). *Impact of code context and prompting strategies on automated unit test generation with modern general-purpose large language models* [Preprint]. arXiv:2507.14256 | GPT-4.5, o3, o4-mini-high, Claude 3.7 Sonnet, Gemini 2.5 Pro, DeepSeek-V3 / Python | Nearly the same model line-up, mutation score, docstring vs implementation ablation, custom leakage-free subjects |
| F4 | Kumar, C., Ponaka, U. S., Naidu, P. V. L. N., Bhuvaneswari, P., Prasad, M., & Singh, S. K. (2025). AI-powered unit test generation via multi-LLM chaining: A case study with GPT-4o, Gemini, and Claude-3.5. *IEEE Access, 13*, 204058–204071. https://doi.org/10.1109/ACCESS.2025.3637221 | GPT-4o, Gemini, Claude 3.5 Sonnet / Java | Same toolchain (JUnit + JaCoCo + PIT) and vendors; focus on chaining models |
| F5 | Konstantinou, M., Tambon, F., & Papadakis, M. (2026). *On the risk of coding before testing: An empirical study on LLM-based test generation workflow* [Preprint]. arXiv:2607.05139 | incl. Claude Haiku 4.5, reasoning models / Python | Tests generated after seeing faulty code detected fewer faults than tests from the specification alone |
| F6 | Bodicoat, A., Jahangirova, G., & Terragni, V. (2025). Understanding LLM-driven test oracle generation. In *2025 IEEE/ACM International Conference on AI-powered Software (AIware)*. https://doi.org/10.1109/AIware69974.2025.00011 | GPT-4o, StarCoder / Java | Oracle correctness on real bugs; class-level context helps |
| F7 | Lira, W. A. L., Santos Neto, P. de A. dos, Avelino, G. A., & Osório, L. F. M. (2025). Evaluating the effectiveness and cost-efficiency of large language models in automated unit test generation. In *Anais do SBQS 2025* (pp. 108–119). https://doi.org/10.5753/sbqs.2025.13853 | several commercial tiers / Python | Model tier and cost comparison; docstring effect |
| F8 | Guilherme, V., & Vincenzi, A. (2023). An initial investigation of ChatGPT unit test generation capability. In *Proceedings of SAST 2023* (pp. 15–24). https://doi.org/10.1145/3624032.3624035 | ChatGPT / Java | Java + mutation score + many repeated generations |
| F9 | Zhang, Q., Shang, Y., Fang, C., Gu, S., Zhou, J., & Chen, Z. (2024). *TestBench: Evaluating class-level test case generation capability of large language models* [Preprint]. arXiv:2409.17561 | CodeLlama-13b, GPT-3.5, GPT-4 / Java | Class-level Java; separates compiling from passing; many wrong assertions |
| F10 | Treviño-Villalobos, M., Quesada-López, C., Jiménez-Delgado, E., Quirós-Oviedo, R., & Díaz-Oreiro, I. (2025). A comparative evaluation of ChatGPT, DeepSeek and Gemini in automatic unit test generation: A success rate analysis. In *2025 IEEE AmITIC*. https://doi.org/10.1109/AmITIC68284.2025.11214621 | ChatGPT 4o mini, DeepSeek V3, Gemini 2.5 Flash / C# | Same chatbot families; replicated factorial design |
| F11 | Xu, Q., Wang, G., Briand, L., & Liu, K. (2026). Hallucination to consensus: Multi-agent LLMs for end-to-end JUnit test generation. *ACM TOSEM*. https://doi.org/10.1145/3803418 | multi-agent / Java | Oracle-correctness evaluation design for JUnit |
| F12 | Ouédraogo, W. C., Kaboré, A. K., Li, Y., Tian, H., Koyuncu, A., Klein, J., Lo, D., & Bissyandé, T. F. (2026). Prompt engineering in LLMs for automated unit test generation: A large-scale study. *Empirical Software Engineering*. https://doi.org/10.1007/s10664-026-10840-4 | GPT-3.5, GPT-4, Mistral, Mixtral / Java | Compilability, coverage, mutation, smells across prompting techniques (separate paper from D2) |
| F13 | Ma, T., & Eisty, N. U. (2026). *From business requirements to test assertions: Evaluating LLM-generated oracles on real bugs* [Preprint]. arXiv:2607.10277 | 5 open models / Java | **Specification-based**: oracles generated from business requirements only, no code |
| F14 | Korraprolu, B. R., Pinninti, P., & Reddy, Y. R. (2025). Test case generation for requirements in natural language – An LLM comparison study. In *Proceedings of ISEC 2025*. https://doi.org/10.1145/3717383.3717389 | 6 chat LLMs / Simulink | **Specification-based**: tests from English requirements (not unit tests) |
| F15 | Shi, X., Luo, W., Yang, B., & Tian, H. (2026). *Beyond coverage and mutation: A blind-spot analysis of LLM-generated unit tests* [Preprint]. arXiv. https://arxiv.org/abs/2610.32548 | GPT-5.4, Gemma-4-31B, Gemini-3.6-flash, Qwen3-Coder-30B; temperature 0; Java, JaCoCo + PIT | **Sent by the advisor on 2026-11-23 ("cite it and read the abstract").** BlindSpotEval: obligation-based adequacy (boundary values, control flow, oracle strength). 14,320 tests: incorrect assertions = 15.6% of failures; null / negative / empty arguments covered in only 34.8% / 23.8% / 38.8%; happy-path bias. Supports "coverage and mutation are not enough" |

**Novelty check:** none of the verified studies collects tests through the chatbot web interfaces; all use APIs (F10 does not say).
