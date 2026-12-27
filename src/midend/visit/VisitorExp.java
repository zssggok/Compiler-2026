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
import midend.llvm.instr.AluInstr.AluType;
import midend.llvm.instr.CompareInstr.CompareOp;
import midend.llvm.type.IrBaseType;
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

            return IrBuilder.binary(op, left, right);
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
            return IrBuilder.binary(op, left, right);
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
                return IrBuilder.binary(AluType.SUB, zero, operand);

            } else if (operator.getToken().getType() == TokenType.NOT) {
                // !
                //非0为1
                IrValue compare = IrBuilder.compare(CompareOp.EQ, operand, new IrConstantInt(0));
                //把结果转回int32
                return IrBuilder.cast(compare, IrBaseType.INT32);

            } else {
                throw new IllegalStateException("非法的一元运算符");
            }

        } else if (children.size() >= 2 && children.get(1) instanceof BType) {
            // UnaryExp → '(' BType ')' UnaryExp
            BType bType = (BType) children.get(1);

            UnaryExp operandExp = (UnaryExp) children.get(children.size() - 1);
            IrValue operand = visitUnaryExp(operandExp);

            return IrBuilder.cast(operand, IrTypeConverter.toIrScalar(bType.getDataType()));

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

            if (SymbolManager.isLibraryFunction(symbol)) {
                return switch (symbol.getSymbolName()) {
                    case "get_int" -> IrBuilder.readInt();
                    case "get_char" -> IrBuilder.readChar();
                    case "get_string" -> IrBuilder.readString(arguments.get(0), arguments.get(1));
                    case "put_int" -> IrBuilder.printInt(arguments.get(0));
                    case "put_char" -> IrBuilder.printChar(arguments.get(0));
                    case "put_string" -> IrBuilder.printString(arguments.get(0));
                    default -> throw new IllegalStateException("未知的库函数：" + symbol.getSymbolName());
                };
            }
            return IrBuilder.call((IrFunction) symbol.getIrValue(), arguments);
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
    public static IrBuilder.Condition condition(Cond cond) {
        return logicalOr((LOrExp) cond.getComponents().get(0));
    }

    private static IrBuilder.Condition logicalOr(LOrExp expression) {
        ArrayList<Node> children = expression.getComponents();
        if (children.size() == 1) {
            return logicalAnd((LAndExp) children.get(0));
        }
        return IrBuilder.or(logicalOr((LOrExp) children.get(0)), logicalAnd((LAndExp) children.get(2)));
    }

    private static IrBuilder.Condition logicalAnd(LAndExp expression) {
        ArrayList<Node> children = expression.getComponents();
        if (children.size() == 1) {
            return IrBuilder.condition(() -> visitEqExp((EqExp) children.get(0)));
        }
        return IrBuilder.and(logicalAnd((LAndExp) children.get(0)),
                IrBuilder.condition(() -> visitEqExp((EqExp) children.get(2))));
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

            return IrBuilder.compare(op, left, right);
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

            return IrBuilder.compare(op, left, right);
        }
    }
}
