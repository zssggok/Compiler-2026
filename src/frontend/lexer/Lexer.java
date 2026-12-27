package frontend.lexer;

import error.ErrorHandler;
import java.util.HashMap;

public class Lexer {
    private final String input;
    private final ErrorHandler errorHandler;
    private final HashMap<String, TokenType> KEYWORDS;
    private int pos;
    private int line;
    private Token curToken;

    public Lexer(String source, ErrorHandler errorHandler) {
        this.input = source;
        this.errorHandler = errorHandler;
        this.KEYWORDS = new HashMap<>();
        this.pos = 0;
        this.line = 1;
        fillKeywords();
        nextToken();
    }

    //初始化Keywords
    private void fillKeywords() {
        this.KEYWORDS.put("continue", TokenType.CONTINUETK);
        this.KEYWORDS.put("default", TokenType.DEFAULTTK);
        this.KEYWORDS.put("printf", TokenType.PRINTFTK);
        this.KEYWORDS.put("return", TokenType.RETURNTK);
        this.KEYWORDS.put("static", TokenType.STATICTK);
        this.KEYWORDS.put("break", TokenType.BREAKTK);
        this.KEYWORDS.put("const", TokenType.CONSTTK);
        this.KEYWORDS.put("while", TokenType.WHILETK);
        this.KEYWORDS.put("case", TokenType.CASETK);
        this.KEYWORDS.put("char", TokenType.CHARTK);
        this.KEYWORDS.put("else", TokenType.ELSETK);
        this.KEYWORDS.put("main", TokenType.MAINTK);
        this.KEYWORDS.put("void", TokenType.VOIDTK);
        this.KEYWORDS.put("int", TokenType.INTTK);
        this.KEYWORDS.put("if", TokenType.IFTK);
        this.KEYWORDS.put("switch", TokenType.SWITCHTK);
    }

    public void nextToken() {
        while (true) {
            while (pos < input.length()
                    && Character.isWhitespace(input.charAt(pos))) {
                //跳过空白符号
                advance();
            }

            if (pos >= input.length()) {
                curToken = null;
                return;
            }

            // 判断是否为注释
            if (input.charAt(pos) == '/' && pos + 1 < input.length()) {
                char next = input.charAt(pos + 1);
                if (next == '/') {
                    skipLineComment();
                    continue; //重新处理空白符
                } else if (next == '*') {
                    skipBlockComment();
                    continue;
                }
            }

            break;
        }

        if (pos >= input.length()) {
            curToken = null;
            return;
        }

        char c = input.charAt(pos);
        if (Character.isDigit(c)) {
            //数值常量
            curToken = this.getNumber();

        } else if (c == '\"') {
            //字符串常量
            curToken = this.getString();

        } else if (c == '\'') {
            //字符常量
            curToken = this.getChar();

        } else if (Character.isLetter(c) || c == '_') {
            //标识符与保留字
            curToken = this.getWord();

        } else if ("+-*/%;,:()[]{}<>=!&|".indexOf(c) >= 0) {
            //界符与运算符
            curToken = getSymbol();

        } else {
            throw new IllegalStateException("未预期的字符：" + c);
        }
    }

    private Token getNumber() {
        //识别数值常量
        StringBuilder sb = new StringBuilder();
        while (pos < input.length() && Character.isDigit(input.charAt(pos))) {
            sb.append(input.charAt(pos));
            advance();
        }

        return new Token(TokenType.INTCON, sb.toString(), this.line);
    }

    private Token getString() {
        //识别字符串常量
        StringBuilder sb = new StringBuilder();
        sb.append(input.charAt(pos));
        advance();
        while (pos < input.length() &&  input.charAt(pos) != '\"') {
            sb.append(input.charAt(pos));
            advance();
        }
        sb.append(input.charAt(pos));
        advance();
        return new Token(TokenType.STRCON, sb.toString(), this.line);
    }

    private Token getChar() {
        //识别字符常量
        StringBuilder sb = new StringBuilder();
        sb.append(input.charAt(pos));
        advance();
        while (pos < input.length() &&  input.charAt(pos) != '\'') {
            sb.append(input.charAt(pos));
            if (input.charAt(pos) == '\\') {
                advance();
                sb.append(input.charAt(pos));
            }
            advance();
        }
        sb.append(input.charAt(pos));
        advance();
        return new Token(TokenType.CHARCON, sb.toString(), this.line);
    }

    private Token getWord() {
        //识别标识符和保留字
        StringBuilder sb = new StringBuilder();
        while (pos < input.length() &&
                        (Character.isLetter(input.charAt(pos))
                        ||  input.charAt(pos) == '_'
                        ||  Character.isDigit(input.charAt(pos)))) {
            sb.append(input.charAt(pos));
            advance();
        }
        String word = sb.toString();
        if (KEYWORDS.containsKey(word)) {
            //保留字
            return new Token(KEYWORDS.get(word), word, this.line);
        } else {
            //标识符
            return new Token(TokenType.IDENFR,  word, this.line);
        }
    }

    private Token getSymbol() {
        //界符和标识符
        char c = input.charAt(pos);
        char next = pos + 1 < input.length() ? input.charAt(pos + 1) : '\0';

        if (c == '+') {
            advance();
            return new Token(TokenType.PLUS, "+", line);
        } else if (c == '-') {
            advance();
            return new Token(TokenType.MINU, "-", line);
        } else if (c == '/') {
            advance();
            return new Token(TokenType.DIV, "/", line);
        } else if (c == '%') {
            advance();
            return new Token(TokenType.MOD, "%", line);
        } else if (c == '*') {
            advance();
            return new Token(TokenType.MULT, "*", line);
        } else if (c == '!') {
            if (next == '=') {
                advance();
                advance();
                return new Token(TokenType.NEQ, "!=", line);
            } else {
                advance();
                return new Token(TokenType.NOT, "!", line);
            }
        } else if (c == '=') {
            if (next == '=') {
                advance();
                advance();
                return new Token(TokenType.EQL, "==", line);
            } else {
                advance();
                return new Token(TokenType.ASSIGN, "=", line);
            }
        } else if (c == '<') {
            if (next == '=') {
                advance();
                advance();
                return new Token(TokenType.LEQ, "<=", line);
            } else {
                advance();
                return new Token(TokenType.LSS, "<", line);
            }
        } else if (c == '>') {
            if (next == '=') {
                advance();
                advance();
                return new Token(TokenType.GEQ, ">=", line);
            } else {
                advance();
                return new Token(TokenType.GRE, ">", line);
            }
        } else if (c == '&') {
            if (next == '&') {
                advance();
                advance();
                return new Token(TokenType.AND, "&&", line);
            } else {
                errorHandler.addError(line, 'a');
                advance();
                return new Token(TokenType.AND, "&", line);
            }
        } else if (c == '|') {
            if (next == '|') {
                advance();
                advance();
                return new Token(TokenType.OR, "||", line);
            } else {
                errorHandler.addError(line, 'a');
                advance();
                return new Token(TokenType.OR, "|", line);
            }
        } else if (c == '(') {
            advance();
            return new Token(TokenType.LPARENT, "(", line);
        } else if (c == ')') {
            advance();
            return new Token(TokenType.RPARENT, ")", line);
        } else if (c == '{') {
            advance();
            return new Token(TokenType.LBRACE, "{", line);
        } else if (c == '}') {
            advance();
            return new Token(TokenType.RBRACE, "}", line);
        } else if (c == '[') {
            advance();
            return new Token(TokenType.LBRACK, "[", line);
        } else if (c == ']') {
            advance();
            return new Token(TokenType.RBRACK, "]", line);
        } else if (c == ',') {
            advance();
            return new Token(TokenType.COMMA, ",", line);
        } else if (c == ';') {
            advance();
            return new Token(TokenType.SEMICN, ";", line);
        } else if (c == ':') {
            advance();
            return new Token(TokenType.COLON, ":", line);
        } else {
            throw new IllegalStateException("未预期的符号：" + c);
        }
    }

    private void advance() {
        if (input.charAt(pos) == '\n') {
            line++;
        }
        pos++;
    }

    private void skipLineComment() {
        //跳过行注释
        advance();
        advance();
        while (pos < input.length() && input.charAt(pos) != '\n') {
            advance();
        }
    }

    private void skipBlockComment() {
        //跳过块注释
        advance();
        advance();
        while (pos < input.length()) {
            if (input.charAt(pos) == '*'
                    && pos + 1 < input.length()
                    && input.charAt(pos + 1) == '/') {
                advance();
                advance();
                return;
            }
            advance();
        }
    }

    public Token peekToken() {
        return this.curToken;
    }

}
