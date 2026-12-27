package midend.visit;

import frontend.ast.exp.Exp;
import frontend.ast.exp.LVal;
import midend.llvm.IrBuilder;
import midend.llvm.value.IrValue;
import midend.symbol.ValueSymbol;

public class VisitorLVal {
    public static IrValue visitLValForAssign(LVal lVal) {
        ValueSymbol symbol = lVal.getSymbol();
        IrValue address = symbol.getIrValue();
        if (!symbol.isArray()) {
            return address;
        }
        return IrBuilder.elementAddress(address, VisitorExp.visitExp(lVal.getIndexExp()));
    }

    public static IrValue visitLValForValue(LVal lVal) {
        ValueSymbol symbol = lVal.getSymbol();
        IrValue address = symbol.getIrValue();
        if (!symbol.isArray()) {
            return IrBuilder.load(address);
        }

        Exp index = lVal.getIndexExp();
        if (index == null) {
            // 数组作为实参时传首元素地址。
            return IrBuilder.elementAddress(address, 0);
        }
        return IrBuilder.load(IrBuilder.elementAddress(address, VisitorExp.visitExp(index)));
    }
}