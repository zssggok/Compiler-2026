package midend.llvm.instr.io;

import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrValue;

public class PrintCharInstr extends IoInstr {

    public PrintCharInstr(IrValue printValue) {
        super(IrBaseType.VOID, null);
        this.addUseValue(printValue);
    }

    public IrValue getPrintValue() {
        return useValueList.get(0);
    }

    public static String getDeclare() {
        return "declare void @put_char(i8)";
    }

    @Override
    public String toString() {
        //eg: call void @put_char(i8 %v1)
        return "call void @put_char(i8 " + getPrintValue().getIrName() + ")";
    }
}