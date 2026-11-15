package error;

import java.util.ArrayList;

public class ErrorHandler {
    private ArrayList<CompileError> compileErrors;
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
