# JUnit Prompt v2

发给**所有配置**的同一份 prompt，只替换 `{{CLASS_NAME}}` 和 `{{SOURCE_CODE}}`。相对 v1 只加了 "Java 17" 一句（v2 的被测类用了 record / switch 表达式）。改 prompt 必须升版本号，不同版本的结果不能混用。

The same prompt for every configuration. Only `{{CLASS_NAME}}` and `{{SOURCE_CODE}}` are replaced. Compared with v1 the only change is the "Java 17" line.

---

````text
You are an expert Java developer. Write a JUnit 5 test class for the Java class below.

Requirements:
- Java 17. Use JUnit 5 (Jupiter) only: org.junit.jupiter.api.* and org.junit.jupiter.params.* are available. Do NOT use Mockito, AssertJ, Hamcrest, or any other library.
- The test class must be named {{CLASS_NAME}}Test and be in package edu.neu.testgen.
- Cover normal behavior, edge cases, and error handling (expected exceptions).
- The tests must compile and pass against the code as written.
- Output only the complete Java file in a single code block, with no explanation.

```java
{{SOURCE_CODE}}
```
````
