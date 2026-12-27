package midend.visit;

import frontend.ast.Node;
import frontend.ast.decl.ConstDecl;
import frontend.ast.decl.ConstDef;
import frontend.ast.decl.Decl;
import frontend.ast.decl.VarDecl;
import frontend.ast.decl.VarDef;
import frontend.ast.exp.Exp;
import frontend.ast.token.StringConst;
import frontend.ast.value.InitVal;
import midend.llvm.IrBuilder;
import midend.llvm.constant.IrConstant;
import midend.llvm.constant.IrConstantArray;
import midend.llvm.constant.IrConstantChar;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.type.IrArrayType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;
import midend.symbol.ValueSymbol;

import java.util.ArrayList;

public class VisitorDecl {
    public static void visitDecl(Decl decl) {
        //Decl → ConstDecl | VarDecl
        Node child = decl.getComponents().get(0);

        if (child instanceof ConstDecl) {
            //常量声明
            visitConstDecl((ConstDecl) child);
        } else if (child instanceof VarDecl) {
            //变量声明
            visitVarDecl((VarDecl) child);
        } else {
            throw new IllegalStateException("非法的声明");
        }
    }

    /*
    Part1:处理常量
     */
    public static void visitConstDecl(ConstDecl constDecl) {
        for (Node child : constDecl.getComponents()) {
            if (child instanceof ConstDef) {
                visitConstDef((ConstDef) child);
            }
        }
    }

    public static void visitConstDef(ConstDef constDef) {
        //获取符号
        ValueSymbol symbol = constDef.getSymbol();
        //获取符号的初始值
        IrConstant initialValue = getSavedInitialValue(symbol);

        if (symbol.isGlobal()) {
            //全局常量
            createGlobalStorage(symbol, initialValue);
        } else {
            //局部常量
            //先申明一个存储空间
            IrValue address = createLocalStorage(symbol);

            if (!symbol.isArray()) {
                //标量
                IrBuilder.store(address, initialValue);
            } else {
                //数组：将保存好的初值逐元素写入
                IrConstantArray array = (IrConstantArray) initialValue;
                ArrayList<IrConstant> elements = array.getInitialValues();

                for (int i = 0; i < elements.size(); i++) {
                    storeArrayElement(address, i, elements.get(i));
                }
            }
        }
    }

    /*
    Part2:处理变量
     */
    public static void visitVarDecl(VarDecl varDecl) {
        for (Node child : varDecl.getComponents()) {
            if (child instanceof VarDef) {
                visitVarDef((VarDef) child);
            }
        }
    }

    public static void visitVarDef(VarDef varDef) {
        ValueSymbol symbol = varDef.getSymbol();

        if (symbol.isGlobal() || symbol.isStatic()) {
            //全局变量、static局部变量
            IrConstant initialValue = getSavedInitialValue(symbol);
            createGlobalStorage(symbol, initialValue);
        } else {
            //先声明一个变量
            IrValue address = createLocalStorage(symbol);
            //检查是否有初始化
            InitVal initVal = null;
            for (Node child : varDef.getComponents()) {
                if (child instanceof InitVal) {
                    initVal = (InitVal) child;
                    break;
                }
            }

            if (initVal != null) {
                if (symbol.isArray()) {
                    //数组
                    initializeLocalArray(symbol, address, initVal);
                } else {
                    //标量
                    initializeLocalScalar(initVal, address);
                }
            }
        }

    }

    /*
    Part3:初始值的提取
     */
    private static IrConstant getSavedInitialValue(ValueSymbol symbol) {
        //获取存储好的初始值
        ArrayList<Integer> values = symbol.getInitialValues();

        if (!symbol.isArray()) {
            //变量，直接返回一个标量
            return createElementConstant(symbol, values.get(0));
        } else {
            //数组
            ArrayList<IrConstant> elements = new ArrayList<>();
            for (int value : values) {
                elements.add(createElementConstant(symbol, value));
            }
            return new IrConstantArray(symbol.getArrayLength(), getScalarType(symbol), elements);
        }
    }

    private static void initializeLocalArray(ValueSymbol symbol, IrValue address, InitVal initVal) {
        //数组变量的初始化
        int length = symbol.getArrayLength();

        //字符串形式
        for (Node child : initVal.getComponents()) {
            if (child instanceof StringConst) {
                ArrayList<Integer> bytes = ((StringConst) child).getByteValues();

                for (int i = 0; i < length; i++) {
                    //少了就补0
                    int value = i < bytes.size() ? bytes.get(i) : 0;
                    storeArrayElement(address, i, new IrConstantChar(value));
                }

                return;
            }
        }

        //表达式列表形式
        int index = 0;
        for (Node child : initVal.getComponents()) {
            if (child instanceof Exp) {
                IrValue value = VisitorExp.visitExp((Exp) child);
                storeArrayElement(address, index, value);
                index++;
            }
        }

        //有初始化，但未显式提供的元素补零
        while (index < length) {
            storeArrayElement(address, index, createElementConstant(symbol, 0));
            index++;
        }
    }

    private static void initializeLocalScalar(InitVal initVal, IrValue address) {
        Exp initExp = (Exp) initVal.getComponents().get(0);
        IrValue initialValue = VisitorExp.visitExp(initExp);
        IrBuilder.store(address, initialValue);
    }

    private static void createGlobalStorage(ValueSymbol symbol, IrConstant initialValue) {
        symbol.setIrValue(IrBuilder.createGlobalValue(initialValue));
    }

    private static IrValue createLocalStorage(ValueSymbol symbol) {
        IrValue address = IrBuilder.local(getObjectType(symbol));
        symbol.setIrValue(address);
        return address;
    }

    private static void storeArrayElement(IrValue arrayAddress, int index, IrValue value) {
        IrBuilder.store(IrBuilder.elementAddress(arrayAddress, index), value);
    }

    private static IrType getScalarType(ValueSymbol symbol) {
        //获取标量类型
        return IrTypeConverter.toIrScalar(symbol.getSymbolType().baseType());
    }

    private static IrType getObjectType(ValueSymbol symbol) {
        //获取对象类型
        IrType elementType = getScalarType(symbol);

        if (symbol.isArray()) {
            return new IrArrayType(symbol.getArrayLength(), elementType);
        } else {
            return elementType;
        }
    }

    private static IrConstant createElementConstant(ValueSymbol symbol, int value) {
        //获取标量常量
        if (symbol.isChar()) {
            return new IrConstantChar(value);
        } else {
            return new IrConstantInt(value);
        }
    }
}
