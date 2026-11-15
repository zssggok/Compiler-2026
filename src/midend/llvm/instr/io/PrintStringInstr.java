package midend.llvm.instr.io;

import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrValue;

public class PrintStringInstr extends IoInstr {
    public PrintStringInstr(IrValue printValue) {
        super(IrBaseType.VOID, null);
        this.addUseValue(printValue);
    }

    public IrValue getPrintValue() {
        return useValueList.get(0);
    }

    public static String getDeclare() {
        return "declare void @put_string(i8*)";
    }

    @Override
    public String toString() {
        //eg: call void @put_string(i8* %str)
        return "call void @put_string(i8* " + getPrintValue().getIrName() + ")";
    }
}