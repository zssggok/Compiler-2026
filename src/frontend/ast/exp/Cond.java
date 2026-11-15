package frontend.ast.exp;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.exp.recursion.LOrExp;
import midend.symbol.DataType;

public class Cond extends Node {
    private DataType dataType = DataType.ERROR;

    public Cond() {
        super(SyntaxType.COND_EXP);
    }

    @Override
    public void parse() {
        //LorExp
        this.addNode(new LOrExp());
    }

    public DataType getDataType() {
        return dataType;
    }

    @Override
    public void visit() {
        super.visit();

        LOrExp expression = (LOrExp) components.get(0);

        if (expression.getDataType() == DataType.ERROR) {
            dataType = DataType.ERROR;
        } else {
            dataType = DataType.INT;
        }
    }
}
