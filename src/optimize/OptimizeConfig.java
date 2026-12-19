package optimize;

public class OptimizeConfig {
    /*
    Part1:总开关与导出配置
     */
    //总优化开关（true用于评测提交，false走原始全栈式生成用于对比）
    public static boolean ENABLE_OPTIMIZATION = true;
    //导出优化前/后LLVM IR
    public static boolean DUMP_IR_BEFORE_OPT = false;
    public static boolean DUMP_IR_AFTER_OPT = false;

    /*
    Part2:中端优化开关
     */
    public static boolean ENABLE_SIMPLIFY_CFG = true;
    public static boolean ENABLE_MEM2REG = true;
    public static boolean ENABLE_CONST_FOLD = true;
    public static boolean ENABLE_DCE = true;
    public static boolean ENABLE_FUNC_INLINE = true;

    /*
    Part3:循环专项优化开关
     */
    public static boolean ENABLE_LOOP_ROTATE = true;
    public static boolean ENABLE_LICM = true;
    public static boolean ENABLE_LOOP_INDUCTION = true;

    /*
    Part4:后端优化开关
     */
    public static boolean ENABLE_REG_ALLOC = true;
    public static boolean ENABLE_DIV_MUL_OPT = true;

    //解析命令行参数（无参数时保持默认全开，兼容评测机）
    public static void parseArgs(String[] args) {
        if (args == null) return;
        for (String arg : args) {
            switch (arg) {
                case "--no-opt" -> ENABLE_OPTIMIZATION = false;
                case "--opt" -> ENABLE_OPTIMIZATION = true;
                case "--dump-ir" -> {
                    DUMP_IR_BEFORE_OPT = true;
                    DUMP_IR_AFTER_OPT = true;
                }
                default -> {}
            }
        }
    }
}
