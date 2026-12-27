2026年编译实验

2026.11.15 我正在编写第一版代码生成作业，当前目标是LLVM

2026.11.19 我正在编写第二版代码生成作业，当前目标是MIPS

## 编译模式

在含有 `testfile.txt` 的工作目录运行 `java -cp <classes> Compiler <mode>`。成功时生成
`mips.txt`，发现源码错误时生成 `error.txt`。省略参数时使用 `OptimizeConfig` 中的默认设置。

| 参数 | 编译路径 | 用途 |
| --- | --- | --- |
| `--no-opt` | 原始 IR → 普通 MIPS 后端 | 先验证新增文法 |
| `--midend-only` | 中端优化 → 退出 SSA → 普通 MIPS 后端 | 单独验证中端优化 |
| `--full-opt` | 中端优化 → 退出 SSA → 优化 MIPS 后端 | 验证完整优化 |

## 单项优化开关

在 `src/optimize/OptimizeConfig.java` 中把对应的 `ENABLE_...` 改为 `false`，即可关闭该项。
例如关闭 `ENABLE_CSE` 仍可保留 `ENABLE_LOAD_FORWARDING`。其他已启用的 Pass 会继续运行，
但可匹配到的 IR 可能随上游变换改变。

| 优化 | 开关 |
| --- | --- |
| 公共子表达式消除 | `ENABLE_CSE` |
| 复用支配当前调用点的同参纯函数调用 | `ENABLE_PURE_CALL_CSE` |
| 基本块内的加载复用及存储到加载转发 | `ENABLE_LOAD_FORWARDING` |
| 跨不相交对象写入复用加载值 | `ENABLE_DISJOINT_STORE_FORWARDING` |
| CFG 化简、Mem2Reg、常量折叠 | `ENABLE_SIMPLIFY_CFG`、`ENABLE_MEM2REG`、`ENABLE_CONST_FOLD` |
| 死指令和死函数删除 | `ENABLE_DCE`、`ENABLE_DEAD_FUNCTION_ELIM` |
| 普通内联和递归内联 | `ENABLE_FUNC_INLINE`、`ENABLE_RECURSIVE_INLINE` |
| 循环旋转、不变式外提、循环内存提升 | `ENABLE_LOOP_ROTATE`、`ENABLE_LICM`、`ENABLE_LOOP_MEMORY_PROMOTION` |
| 循环不变纯调用的首次执行结果缓存 | `ENABLE_LOOP_CALL_CACHE` |
| 循环数组基址外提、GEP 规范化 | `ENABLE_GLOBAL_BASE_HOIST`、`ENABLE_LOOP_GEP_CANONICALIZATION` |
| 循环闭式化简、归纳乘法削弱、归纳地址削弱 | `ENABLE_LOOP_CLOSED_FORM`、`ENABLE_LOOP_MUL_STRENGTH_REDUCTION`、`ENABLE_LOOP_GEP_STRENGTH_REDUCTION` |
| 寄存器分配、常量乘除削弱、非负分析 | `ENABLE_REG_ALLOC`、`ENABLE_DIV_MUL_OPT`、`ENABLE_NON_NEGATIVE_ANALYSIS` |
| 同一基本块内复用硬件除法的商和余数 | `ENABLE_DIV_REM_REUSE` |
| 比较分支融合、地址折叠、立即数选择 | `ENABLE_COMPARE_BRANCH_FUSION`、`ENABLE_ADDRESS_FOLDING`、`ENABLE_IMMEDIATE_SELECTION` |
| 提前返回路径、尾调用、利用顺序落入省跳转 | `ENABLE_SHRINK_WRAPPING`、`ENABLE_TAIL_CALLS`、`ENABLE_FALLTHROUGH` |

`ENABLE_LOOP_INDUCTION` 保留为三个归纳变量优化的组开关。选用 `--midend-only` 时，普通后端
不读取优化后端的开关。退出 SSA 以及重写控制流后清理失效的块和边属于生成有效代码所需的步骤。

## 阅读顺序

1. **编译入口。** 从 `src/Compiler.java` 跟到词法分析、语法分析和语义检查，然后看原始 IR 在哪里生成、编译路径在哪里分流。
2. **声明和类型。** 从 `BType` / `FuncType` 看 `TypeKeyword` 如何识别关键字，再读 `DataType` 和 `SymbolType`。基本类型、数组、`const`、`static` 分开表示。`IrTypeConverter` 负责映射标量类型及生成扩展和截断指令。
3. **新增语句。** 以 `Stmt.parseWhileStmt()`、`Stmt.visit()` 和 `VisitorStmt.visitWhileStmt()` 为例，依次看节点如何解析、检查、生成 IR。新增 `for` 时，可以复用基本块、跳转和 `IrBuilder.enterLoop(breakTarget, continueTarget)`，把 `continue` 指到更新块。
4. **两套后端。** `Optimizer.lowerOutOfSsa()` 先将 Phi 节点转成显式拷贝，再选择后端。普通后端在 `MipsBuilder.enterFunction()` 统一分配栈槽，优化后端通过 `OptMipsGenerator` 进行寄存器分配和指令选择。能用已有 IR 表达的新文法可以直接经过这两套后端。
