package frontend.ast.stmt;

import frontend.ast.Node;
import frontend.ast.SyntaxType;
import frontend.ast.token.TokenNode;
import frontend.lexer.TokenType;
import frontend.ast.value.Number;

import java.util.ArrayList;

public class CaseStmt extends Node {
    public CaseStmt() {
        super(SyntaxType.CASE_STMT);
    }

    /*
    Part1:语法分析部分
     */
    @Override
    public void parse() {
        if (getPresentTokenType() == TokenType.CASETK) {
            //case
            this.addNode(new TokenNode());
            //number
            this.addNode(new Number());
        } else if (getPresentTokenType() == TokenType.DEFAULTTK) {
            //default
            this.addNode(new TokenNode());
        }
        //:
        this.addNode(new TokenNode());
        while (getPresentTokenType() != TokenType.CASETK &&
                getPresentTokenType() != TokenType.DEFAULTTK &&
                getPresentTokenType() != TokenType.RBRACE &&
                getPresentTokenType() != TokenType.EOF) {
            this.addNode(new Stmt());
        }
    }

    /*
    Part2:语义分析部分
     */
    @Override
    public void visit() {
        super.visit();
    }

    public Number getCaseNumber() {
        TokenNode first = (TokenNode) components.get(0);

        if (first.getToken().getType() == TokenType.CASETK) {
            return (Number) components.get(1);
        }

        return null;
    }

    public ArrayList<Stmt> getStmts() {
        ArrayList<Stmt> statements = new ArrayList<>();

        for (Node child : components) {
            if (child instanceof Stmt) {
                statements.add((Stmt) child);
            }
        }

        return statements;
    }
}
