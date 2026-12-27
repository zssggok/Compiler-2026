package frontend.ast.exp;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.exp.recursion.AddExp;
import midend.symbol.DataType;

public class ConstExp extends Node {
    private DataType dataType = DataType.ERROR;

    public ConstExp() {
        super(SyntaxType.CONST_EXP);
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        //addExp
        this.addNode(new AddExp());
    }

    /*
    Part2:语义分析部分
     */
    @Override
    public void visit() {
        super.visit();

        AddExp addExp = (AddExp) components.get(0);
        dataType = addExp.getDataType();
    }

    public DataType getDataType() {
        return dataType;
    }

    public int calculateConstValue() {
        AddExp addExp = (AddExp) components.get(0);
        return addExp.calculateConstValue();
    }
}
