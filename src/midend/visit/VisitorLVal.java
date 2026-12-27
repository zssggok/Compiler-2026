package midend.visit;

import frontend.ast.exp.Exp;
import frontend.ast.exp.LVal;
import midend.llvm.IrBuilder;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.instr.GepInstr;
import midend.llvm.instr.LoadInstr;
import midend.llvm.value.IrValue;
import midend.symbol.ValueSymbol;

public class VisitorLVal {
    public static IrValue visitLValForAssign(LVal lVal) {
        //获取变量的地址
        ValueSymbol symbol = lVal.getSymbol();
        IrValue address = getStorage(symbol);
        Exp indexExp = lVal.getIndexExp();
        //这里返回的是符号对应的地址
        if (!symbol.isArray()) {
            //标量
            return address;
        } else {
            //数组
            return getElementAddress(address, indexExp);
        }
    }

    public static IrValue visitLValForValue(LVal lVal) {
        //变量返回值
        ValueSymbol symbol = lVal.getSymbol();
        IrValue address = getStorage(symbol);
        Exp indexExp = lVal.getIndexExp();
        //这里返回的是符号对应的值
        if (symbol.isArray()) {
            //数组类型
            IrValue finalAddress = null;
            if (indexExp == null) {
                //数组名
                finalAddress = getStartAddress(address);
                return finalAddress;
            } else {
                //数组元素
                finalAddress = getElementAddress(address, indexExp);
                IrValue load = getLoadValue(finalAddress);
                return load;
            }
        }
        else {
            //标量类型
            IrValue load = getLoadValue(address);
            return load;
        }
    }

    /*
    Part1:指令的便捷使用方法
     */
    private static IrValue getElementAddress(IrValue address, Exp indexExp) {
        IrValue index = VisitorExp.visitExp(indexExp);
        return createGep(address, index);
    }

    private static IrValue getStartAddress(IrValue address) {
        return createGep(address, new IrConstantInt(0));
    }

    private static IrValue createGep(IrValue address, IrValue index) {
        GepInstr gep = new GepInstr(IrBuilder.getLocalVarName(), address, index);
        IrBuilder.addInstr(gep);
        return gep;
    }

    private static IrValue getLoadValue(IrValue address) {
        LoadInstr load = new LoadInstr(IrBuilder.getLocalVarName(), address);
        IrBuilder.addInstr(load);
        return load;
    }

    /*
    Part2:其它辅助方法
     */
    private static IrValue getStorage(ValueSymbol symbol) {
        IrValue address = symbol.getIrValue();
        return address;
    }
}