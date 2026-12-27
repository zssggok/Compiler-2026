package error;

import java.util.ArrayList;

public class ErrorHandler {
    //记录错误的容器
    private ArrayList<CompileError> compileErrors;
    //错误开关
    private boolean recordEnabled = true;

    public ErrorHandler() {
        compileErrors = new ArrayList<>();
    }

    public void addError(int line, char kind) {
        if (!recordEnabled) {
            return;
        }
        CompileError newError = new CompileError(line, kind);
        this.compileErrors.add(newError);
    }

    public ArrayList<CompileError> getCompileErrors() {
        return compileErrors;
    }

    public boolean isEmpty() {
        return compileErrors.isEmpty();
    }

    public void stopRecordError() {
        this.recordEnabled = false;
    }

    public void resumeRecordError() {
        this.recordEnabled = true;
    }

}
