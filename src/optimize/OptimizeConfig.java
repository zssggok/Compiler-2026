package optimize;

public class OptimizeConfig {
    /*
    Part1:总开关与导出配置
     */
    // 总开关；关闭时跳过中端优化，直接使用普通 MIPS 后端。
    public static boolean ENABLE_OPTIMIZATION = true;
    // 后端选择：总开关开启时，true 使用优化后端，false 使用普通后端。
    public static boolean ENABLE_OPTIMIZED_BACKEND = true;
    //调试输出：将前端生成的原始 IR 写入 ir_before_opt.txt。
    public static boolean DUMP_IR_BEFORE_OPT = false;
    //调试输出：将中端优化后、退出 SSA 前的 IR 写入 ir_after_opt.txt。
    public static boolean DUMP_IR_AFTER_OPT = false;

    /*
    Part2:中端优化开关
     */
    // 控制流化简：折叠已知分支，合并基本块，清理不可达块
    public static boolean ENABLE_SIMPLIFY_CFG = true;
    // SSA 构造：将可提升的局部标量从内存读写转为 SSA 值
    public static boolean ENABLE_MEM2REG = true;
    // 标量化简：预先计算常量表达式，简化代数恒等式
    public static boolean ENABLE_CONST_FOLD = true;
    // 公共子表达式消除：用已经求得的相同运算结果
    public static boolean ENABLE_CSE = true;
    // 纯函数调用消除：复用已经执行过的同参纯函数调用结果
    public static boolean ENABLE_PURE_CALL_CSE = true;
    // 基本块内加载转发：复用同一地址先前读到或刚写入的值
    public static boolean ENABLE_LOAD_FORWARDING = true;
    // 别名分析辅助加载转发：写入已知不相交的对象后仍可复用原来的值
    public static boolean ENABLE_DISJOINT_STORE_FORWARDING = true;
    // 死指令消除：删除结果无用且可以安全省略的指令
    public static boolean ENABLE_DCE = true;
    // 死函数消除：删除从 main 的调用链上无法到达的函数
    public static boolean ENABLE_DEAD_FUNCTION_ELIM = true;
    // 函数内联：将符合条件的非递归函数体展开到调用处
    public static boolean ENABLE_FUNC_INLINE = true;
    // 递归内联：有限展开符合条件的小型自递归函数
    public static boolean ENABLE_RECURSIVE_INLINE = true;

    /*
    Part3:循环专项优化开关
     */
    // 循环旋转：把符合条件的前测循环改为入口检查加后测循环
    public static boolean ENABLE_LOOP_ROTATE = true;
    // 循环不变代码外提：将可安全提前执行的不变指令移到循环外
    public static boolean ENABLE_LICM = true;
    // 循环内存提升：将对同一地址的反复读写改为循环内更新临时值、退出时写回
    public static boolean ENABLE_LOOP_MEMORY_PROMOTION = true;
    // 循环调用缓存：首次到达循环不变的纯调用时计算，后续迭代复用结果
    public static boolean ENABLE_LOOP_CALL_CACHE = true;
    // 数组基址外提：在循环外计算并复用全局数组的首元素地址
    public static boolean ENABLE_GLOBAL_BASE_HOIST = true;
    // 地址表达式规范化：将 GEP 的下标拆成循环不变部分与变化部分
    public static boolean ENABLE_LOOP_GEP_CANONICALIZATION = true;
    // 归纳变量优化组开关：控制下面的闭式化简、乘法削弱和地址削弱
    public static boolean ENABLE_LOOP_INDUCTION = true;
    // 循环闭式化简：能证明正确时，直接计算计数循环的结果并跳过迭代
    public static boolean ENABLE_LOOP_CLOSED_FORM = true;
    // 归纳变量乘法削弱：将迭代中的乘法改为按步递加
    public static boolean ENABLE_LOOP_MUL_STRENGTH_REDUCTION = true;
    // 归纳变量地址削弱：用指针递增替代循环中的重复下标寻址
    public static boolean ENABLE_LOOP_GEP_STRENGTH_REDUCTION = true;

    /*
    Part4:后端优化开关
     */
    // 寄存器分配：用图着色分配寄存器，关闭时优化后端使用全溢出栈槽方案
    public static boolean ENABLE_REG_ALLOC = true;
    // 常量运算强度削弱：用较便宜的指令序列实现常量乘、除和取模
    public static boolean ENABLE_DIV_MUL_OPT = true;
    // 除法结果复用：同一基本块内可让相同操作数的商和余数共用一次硬件除法
    public static boolean ENABLE_DIV_REM_REUSE = true;
    // 值域分析：在中端识别非负值，供优化后端选择更短的常量除法和取模序列
    public static boolean ENABLE_NON_NEGATIVE_ANALYSIS = true;
    // 分支指令融合：把只用于分支的比较并入跳转指令序列
    public static boolean ENABLE_COMPARE_BRANCH_FUSION = true;
    // 地址折叠：把可折叠的常量偏移并入内存读写指令
    public static boolean ENABLE_ADDRESS_FOLDING = true;
    // 函数栈帧优化：简单的提前返回路径可跳过栈帧建立与保存寄存器
    public static boolean ENABLE_SHRINK_WRAPPING = true;
    // 尾调用优化：符合条件时用跳转替代调用后立即返回
    public static boolean ENABLE_TAIL_CALLS = true;
    // 指令选择：常量操作数可编码时，优先使用立即数形式的运算或比较指令
    public static boolean ENABLE_IMMEDIATE_SELECTION = true;
    // 控制流布局：允许直接执行到紧邻的目标块，省去跳转
    public static boolean ENABLE_FALLTHROUGH = true;
}
