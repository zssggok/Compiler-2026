package midend.visit;

import frontend.ast.Node;
import frontend.ast.exp.*;
import frontend.ast.exp.recursion.*;
import frontend.ast.func.FuncRealParamS;
import frontend.ast.token.BType;
import frontend.ast.token.Ident;
import frontend.ast.token.TokenNode;
import frontend.ast.value.Number;
import frontend.lexer.TokenType;
import midend.llvm.IrBuilder;
import midend.llvm.constant.IrConstantChar;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.instr.*;
import midend.llvm.instr.AluInstr.AluType;
import midend.llvm.instr.CompareInstr.CompareOp;
import midend.llvm.instr.io.*;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;
import midend.symbol.DataType;
import midend.symbol.FuncSymbol;
import midend.symbol.SymbolManager;

import java.util.ArrayList;

public class VisitorExp {

    public static IrValue visitExp(Exp exp) {
        AddExp addExp = (AddExp) exp.getComponents().get(0);
        return visitAddExp(addExp);
    }

    /*
    Part1:算术表达式类
     */
    public static IrValue visitAddExp(AddExp addExp) {
        ArrayList<Node> children = addExp.getComponents();

        if (children.size() == 1) {
            //AddExp → MulExp
            return visitMulExp((MulExp) children.get(0));
        } else {
            //AddExp → AddExp ('+' | '-') MulExp
            AddExp leftExp = (AddExp) children.get(0);
            TokenNode operator = (TokenNode) children.get(1);
            MulExp rightExp = (MulExp) children.get(2);

            //左右操作数
            IrValue left = visitAddExp(leftExp);
            IrValue right = visitMulExp(rightExp);

            AluType op = switch (operator.getToken().getType()) {
                case PLUS -> AluType.ADD;
                case MINU -> AluType.SUB;
                default -> throw new IllegalStateException("Unexpected arithmetic operator: " + operator.getToken());
            };

            return generateAlu(op, left, right);
        }
    }

    public static IrValue visitMulExp(MulExp mulExp) {
        ArrayList<Node> children = mulExp.getComponents();

        if (children.size() == 1) {
            //MulExp → UnaryExp
            return visitUnaryExp((UnaryExp) children.get(0));
        } else {
            //MulExp → MulExp ('*' | '/' | '%') UnaryExp
            MulExp leftExp = (MulExp) children.get(0);
            TokenNode operator = (TokenNode) children.get(1);
            UnaryExp rightExp = (UnaryExp) children.get(2);

            IrValue left = visitMulExp(leftExp);
            IrValue right = visitUnaryExp(rightExp);

            AluType op = switch (operator.getToken().getType()) {
                case MULT -> AluType.MUL;
                case DIV -> AluType.SDIV;
                case MOD -> AluType.SREM;
                default -> throw new IllegalStateException("Unexpected arithmetic operator: " + operator.getToken());
            };
            return generateAlu(op, left, right);
        }
    }

    public static IrValue visitUnaryExp(UnaryExp unaryExp) {
        if (unaryExp.isMinIntLiteral()) {
            //处理极端情况
            return new IrConstantInt(Integer.MIN_VALUE);
        }

        ArrayList<Node> children = unaryExp.getComponents();
        Node first = children.get(0);

        if (first instanceof PrimaryExp) {
            // UnaryExp → PrimaryExp
            return visitPrimaryExp((PrimaryExp) first);
        } else if (first instanceof UnaryOp) {
            // UnaryExp → UnaryOp UnaryExp
            UnaryOp operator = (UnaryOp) first;
            UnaryExp operandExp = (UnaryExp) children.get(1);
            IrValue operand = visitUnaryExp(operandExp);

            if (operator.getToken().getType() == TokenType.PLUS) {
                // +
                return operand;

            } else if (operator.getToken().getType() == TokenType.MINU) {
                // -
                IrValue zero;
                if (operand.getIrType() == IrBaseType.INT8) {
                    zero = new IrConstantChar(0);
                }
                else {
                    zero = new IrConstantInt(0);
                }
                return generateAlu(AluType.SUB, zero, operand);

            } else if (operator.getToken().getType() == TokenType.NOT) {
                // !
                //非0为1
                IrValue compare = generateCompare(CompareOp.EQ, operand, new IrConstantInt(0));
                //把结果转回int32
                return IrTypeConverter.convert(compare, IrBaseType.INT32);

            } else {
                throw new IllegalStateException("非法的一元运算符");
            }

        } else if (children.size() >= 2 && children.get(1) instanceof BType) {
            // UnaryExp → '(' BType ')' UnaryExp
            BType bType = (BType) children.get(1);

            UnaryExp operandExp = (UnaryExp) children.get(children.size() - 1);
            IrValue operand = visitUnaryExp(operandExp);

            return IrTypeConverter.convert(operand, IrTypeConverter.toIrScalar(bType.getDataType()));

        }
        else if (first instanceof Ident) {
            // UnaryExp → Ident '(' [FuncRParams] ')'
            FuncSymbol symbol = unaryExp.getFunctionSymbol();

            //查找实参列表
            ArrayList<Exp> actualParams = new ArrayList<>();
            for (Node child : children) {
                if (child instanceof FuncRealParamS) {
                    actualParams = ((FuncRealParamS) child).getActualParams();
                    break;
                }
            }

            //按出现顺序计算实参
            ArrayList<IrValue> arguments = new ArrayList<>();
            for (Exp actualParam : actualParams) {
                arguments.add(visitExp(actualParam));
            }

            //库函数使用专门的IO指令
            if (SymbolManager.isLibraryFunction(symbol)) {
                Instr instr = switch (symbol.getSymbolName()) {
                    case "get_int" -> new GetIntInstr(IrBuilder.getLocalVarName());
                    case "get_char" -> new GetCharInstr(IrBuilder.getLocalVarName());
                    case "get_string" -> new GetStringInstr(arguments.get(0), arguments.get(1));
                    case "put_int" -> new PrintIntInstr(arguments.get(0));
                    case "put_char" -> new PrintCharInstr(arguments.get(0));
                    case "put_string" -> new PrintStringInstr(arguments.get(0));
                    default -> throw new IllegalStateException("未知的库函数：" + symbol.getSymbolName());
                };
                IrBuilder.addInstr(instr);
                return instr;
            } else {
                // 用户定义的函数使用普通 call
                IrFunction function = (IrFunction) symbol.getIrValue();
                String resultName = function.getReturnType() == IrBaseType.VOID ? null : IrBuilder.getLocalVarName();
                CallInstr call = new CallInstr(resultName, function, arguments);
                IrBuilder.addInstr(call);
                return call;
            }
        }
        else {
            throw new IllegalStateException("非法的一元表达式类型");
        }
    }

    public static IrValue visitPrimaryExp(PrimaryExp primaryExp) {
        Node first = primaryExp.getComponents().get(0);

        if (first instanceof Number) {
            //PrimaryExp → Number
            return visitNumber((Number) first);
        }
        else if (first instanceof LVal) {
            // PrimaryExp → LVal
            return VisitorLVal.visitLValForValue((LVal) first);
        }
        else if (primaryExp.getComponents().size() == 3 && primaryExp.getComponents().get(1) instanceof Exp) {
            //PrimaryExp → '(' Exp ')'
            Exp exp = (Exp) primaryExp.getComponents().get(1);
            return visitExp(exp);
        }
        else {
            throw new IllegalStateException("非法的简单表达式类型");
        }

    }

    public static IrValue visitNumber(Number number) {
        if (number.getDataType() == DataType.INT) {
            return new IrConstantInt(number.getValue());
        }
        else if (number.getDataType() == DataType.CHAR) {
            return new IrConstantChar(number.getValue());
        }
        else {
            throw new IllegalStateException("非法的数值类型");
        }
    }

    /*
    Part2:逻辑表达式类
     */
    public static void visitCond(Cond cond, IrBasicBlock trueBlock, IrBasicBlock falseBlock) {
        visitLOrExp((LOrExp) cond.getComponents().get(0), trueBlock, falseBlock);
    }

    public static void visitLOrExp(LOrExp lOrExp, IrBasicBlock trueBlock, IrBasicBlock falseBlock) {
        ArrayList<Node> children = lOrExp.getComponents();
        if (children.size() == 1) {
            // LOrExp → LAndExp
            visitLAndExp((LAndExp) children.get(0), trueBlock, falseBlock);
        } else {
            // LOrExp → LOrExp '||' LAndExp
            IrBasicBlock rightBlock = IrBuilder.createBasicBlock();

            //左边为假才计算右边
            visitLOrExp((LOrExp) children.get(0), trueBlock, rightBlock);

            //右边
            IrBuilder.setCurrentBasicBlock(rightBlock);
            visitLAndExp((LAndExp) children.get(2), trueBlock, falseBlock);
        }
    }

    public static void visitLAndExp(LAndExp lAndExp, IrBasicBlock trueBlock, IrBasicBlock falseBlock) {
        ArrayList<Node> children = lAndExp.getComponents();

        if (children.size() == 1) {
            // LAndExp → EqExp
            IrValue value = visitEqExp((EqExp) children.get(0));
            IrBuilder.addInstr(new BranchInstr(toCondition(value), trueBlock, falseBlock));

        } else {
            //LAndExp → LAndExp '&&' EqExp
            IrBasicBlock rightBlock = IrBuilder.createBasicBlock();

            //左边为真才计算右边
            visitLAndExp((LAndExp) children.get(0), rightBlock, falseBlock);

            //右边
            IrBuilder.setCurrentBasicBlock(rightBlock);
            IrValue right = visitEqExp((EqExp) children.get(2));
            IrBuilder.addInstr(new BranchInstr(toCondition(right), trueBlock, falseBlock));
        }
    }

    public static IrValue visitEqExp(EqExp eqExp) {
        ArrayList<Node> children = eqExp.getComponents();

        // EqExp → RelExp
        if (children.size() == 1) {
            return visitRelExp((RelExp) children.get(0));
        } else {
            // EqExp → EqExp ('==' | '!=') RelExp
            IrValue left = visitEqExp((EqExp) children.get(0));
            TokenNode operator = (TokenNode) children.get(1);
            IrValue right = visitRelExp((RelExp) children.get(2));

            CompareOp op = switch (operator.getToken().getType()) {
                case EQL -> CompareOp.EQ;
                case NEQ -> CompareOp.NE;
                default -> throw new IllegalStateException("非法的相等性运算符");
            };

            return generateCompare(op, left, right);
        }
    }

    public static IrValue visitRelExp(RelExp relExp) {
        ArrayList<Node> children = relExp.getComponents();

        if (children.size() == 1) {
            // RelExp → AddExp
            return visitAddExp((AddExp) children.get(0));
        } else {
            // RelExp → RelExp ('<' | '>' | '<=' | '>=') AddExp
            IrValue left = visitRelExp((RelExp) children.get(0));
            TokenNode operator = (TokenNode) children.get(1);
            IrValue right = visitAddExp((AddExp) children.get(2));

            CompareOp op = switch (operator.getToken().getType()) {
                case LSS -> CompareOp.SLT;
                case GRE -> CompareOp.SGT;
                case LEQ -> CompareOp.SLE;
                case GEQ -> CompareOp.SGE;
                default -> throw new IllegalStateException("非法的关系运算符");
            };

            return generateCompare(op, left, right);
        }
    }

    /*
    Part3:指令生成方法
     */
    private static IrValue generateAlu(AluType operator, IrValue left, IrValue right) {
        IrType resultType = left.getIrType();

        //全部转化为i32来计算
        IrValue left32 = IrTypeConverter.convert(left, IrBaseType.INT32);
        IrValue right32 = IrTypeConverter.convert(right, IrBaseType.INT32);

        AluInstr instr = new AluInstr(IrBuilder.getLocalVarName(), operator, left32, right32);
        IrBuilder.addInstr(instr);

        //把结果转化回去
        return IrTypeConverter.convert(instr, resultType);
    }

    // 生成比较，结果保持为 i1
    private static IrValue generateCompare(CompareOp operator, IrValue left, IrValue right) {
        left = IrTypeConverter.convert(left, IrBaseType.INT32);
        right = IrTypeConverter.convert(right, IrBaseType.INT32);

        CompareInstr compare = new CompareInstr(IrBuilder.getLocalVarName(), operator, left, right);

        IrBuilder.addInstr(compare);
        return compare;
    }

    // 将值转换为分支条件
    private static IrValue toCondition(IrValue value) {
        if (value.getIrType() == IrBaseType.INT1) {
            return value;
        }

        return generateCompare(CompareOp.NE, value, new IrConstantInt(0));
    }
}
