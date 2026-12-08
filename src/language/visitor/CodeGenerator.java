package language.visitor;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import language.ast.*;
import language.symbols.Symbol;
import language.symbols.Type;

/**
 * Fase 5: geração de código para a TAM (Triangle Abstract Machine, Watt & Brown).
 * 
 * Alvo: máquina de pilha. Todo valor (int, bool, char) ocupa UMA palavra:
 *   bool = 0/1, char = código do caractere. double e string NÃO existem na TAM:
 *   usá-los gera erro desta fase ("não suportado pelo alvo TAM").
 *
 * Leiaute de memória (pilha de dados):
 *   - globais: a partir de SB, em ordem de declaração (acesso: d[SB]);
 *   - quadro de uma função (LB aponta para o início dos dados de ligação):
 *       LB-n .. LB-1   parâmetros (o 1º argumento fica mais longe de LB)
 *       LB+0 .. LB+2   dados de ligação (static link, dynamic link, endereço de retorno)
 *       LB+3 ...       variáveis locais, na ordem em que são declaradas
 *   - como a linguagem não tem função aninhada, o static link de toda chamada é SB.
 *
 * Código: JUMP start; <corpo de cada função>; start: reserva globais, inicializa globais,
 *   CALL main, HALT.
 *
 * Formato do arquivo .tam (lido por TAM.Interpreter): cada instrução como quatro inteiros de
 * 32 bits (DataOutputStream.writeInt), na ordem op, r, n, d (a mesma ordem dos campos de
 * TAM.Instruction).
 *
 * Mensagens (uma por linha):
 *   linha L: tipo 'double' não suportado pelo alvo TAM ...
 */
public class CodeGenerator implements Visitor<Void> {

  // --- TAM.Machine: opcodes
  private static final int LOAD = 0, LOADA = 1, LOADL = 3, STORE = 4, CALL = 6, RETURN = 8,
      PUSH = 10, POP = 11, JUMP = 12, JUMPIF = 14, HALT = 15; // 13 = JUMPI (indireto, não usado)
  // --- TAM.Machine: registers
  private static final int CB = 0, PB = 2, SB = 4, LB = 8;
  // --- TAM.Machine: primitives shift (from PB)
  private static final int NOT = 2, NEG = 7, ADD = 8, SUB = 9, MULT = 10, DIV = 11,
      LT = 13, LE = 14, GE = 15, GT = 16, EQ = 17, NE = 18, PUT = 22, PUTEOL = 24, PUTINT = 26;

  private static final int LINK_DATA = 3;
  private static final int MAX_INT = 32767; // Machine.maxintRep

  private static final String[] OPS = {"LOAD", "LOADA", "LOADI", "LOADL", "STORE", "STOREI", "CALL",
      "CALLI", "RETURN", "?", "PUSH", "POP", "JUMP", "JUMPI", "JUMPIF", "HALT"};
  private static final String[] REGS = {"CB", "CT", "PB", "PT", "SB", "ST", "HB", "HT", "LB",
      "L1", "L2", "L3", "L4", "L5", "L6", "CP"};
  private static final String[] PRIMS = {"?", "id", "not", "and", "or", "succ", "pred", "neg", "add",
      "sub", "mult", "div", "mod", "lt", "le", "ge", "gt", "eq", "ne", "eol", "eof", "get", "put",
      "geteol", "puteol", "getint", "putint", "new", "dispose"};

  private final List<int[]> code = new ArrayList<>(); // {op, n, r, d}
  private final Set<String> errors = new LinkedHashSet<>();
  private final Map<Symbol, Integer> entry = new HashMap<>();

  private int frameTop = 0;
  private int currentArgs = 0; // number of arguments on the function generation

  public List<String> getErrors() {
    return new ArrayList<>(this.errors);
  }

  public int size() {
    return this.code.size();
  }

  // Emitting

  private int emit(int op, int n, int r, int d) {
    this.code.add(new int[] {op, n, r, d});
    return this.code.size() - 1;
  }

  private int here() {
    return this.code.size();
  }

  private void patch(int index, int target) {
    this.code.get(index)[3] = target;
  }

  private void primitive(int displacement) {
    emit(CALL, SB, PB, displacement);
  }

  private void error(int line, String message) {
    this.errors.add("linha " + line + ": " + message);
  }

  private void checkType(TypeKind kind, int line, String what) {
    if (kind == TypeKind.DOUBLE || kind == TypeKind.STRING) {
      error(line, "tipo '" + kind.symbol + "' não suportado pelo alvo TAM (" + what + ")");
    }
  }

  private int register(Symbol s) {
    return s.getLevel() == 0 ? SB : LB;
  }

    // Out

    /** Writes the object read and formatted by TAM **/
  public void write(OutputStream out) throws IOException {
    DataOutputStream data = new DataOutputStream(out);
    for (int[] i : this.code) {
      data.writeInt(i[0]); // op
      data.writeInt(i[2]); // r
      data.writeInt(i[1]); // n
      data.writeInt(i[3]); // d
    }
    data.flush();
  }

  /** Readable listing, one instruction per line, in TAM>Disassembler style.*/
  public String listing() {
    StringBuilder sb = new StringBuilder();
    for (int a = 0; a < this.code.size(); a++) {
      int[] i = this.code.get(a);
      int op = i[0], n = i[1], r = i[2], d = i[3];
      sb.append(String.format("%4d: %-6s", a, OPS[op]));
      switch (op) {
        case LOAD, STORE -> sb.append("(").append(n).append(") ").append(d).append("[").append(REGS[r]).append("]");
        case LOADA, JUMP -> sb.append(d).append("[").append(REGS[r]).append("]");
        case LOADL, PUSH -> sb.append(d);
        case CALL -> {
          if (r == PB) {
            sb.append(PRIMS[d]);
          } else {
            sb.append("(").append(REGS[n]).append(") ").append(d).append("[").append(REGS[r]).append("]");
          }
        }
        case RETURN, POP -> sb.append("(").append(n).append(") ").append(d);
        case JUMPIF -> sb.append("(").append(n).append(") ").append(d).append("[").append(REGS[r]).append("]");
        default -> { }
      }
      sb.append('\n');
    }
    return sb.toString();
  }

  // Structure
    
    @Override
  public Void visitProgram(Program node) {
    int jumpToStart = emit(JUMP, 0, CB, 0);

    List<VarDecl> globals = new ArrayList<>();
    FuncDecl main = null;
    int nGlobals = 0;

    for (Node decl : node.getDeclarations()) {
      if (decl instanceof VarDecl v) {
        checkType(v.getType(), v.getLine(), "variável '" + v.getName() + "'");
        v.getSymbol().setDisplace(nGlobals++);
        globals.add(v);
      } else if (decl instanceof FuncDecl f) {
        if (f.getName().equals("main")) {
          main = f;
        }
        f.accept(this);
      }
    }

    patch(jumpToStart, here());
    if (nGlobals > 0) {
      emit(PUSH, 0, 0, nGlobals);
    }
    for (VarDecl v : globals) {
      if (v.hasInit()) {
        v.getInit().accept(this);
      } else {
        emit(LOADL, 0, 0, 0);
      }
      emit(STORE, 1, SB, v.getSymbol().getDisplace());
    }

    if (main == null) {
      error(0, "função 'void main()' não encontrada");
    } else if (main.getReturnType() != TypeKind.VOID || !main.getParams().isEmpty()) {
      error(main.getLine(), "'main' deve ser declarada como 'void main()'");
    } else {
      emit(CALL, SB, CB, this.entry.get(main.getSymbol()));
    }
    emit(HALT, 0, 0, 0);
    return null;
  }

    // LOCAL Var: the initial value, left in the stack top, becomes the variable.
  @Override
  public Void visitVarDecl(VarDecl node) {
    checkType(node.getType(), node.getLine(), "variável '" + node.getName() + "'");
    if (node.hasInit()) {
      node.getInit().accept(this);
    } else {
      emit(LOADL, 0, 0, 0);
    }
    node.getSymbol().setDisplace(this.frameTop++);
    return null;
  }

  @Override
  public Void visitFuncDecl(FuncDecl node) {
    checkType(node.getReturnType(), node.getLine(), "retorno de '" + node.getName() + "'");
    int n = node.getParams().size();
    this.entry.put(node.getSymbol(), here()); // before body: allows recurssion

    for (int i = 0; i < n; i++) {
      Param p = node.getParams().get(i);
      p.accept(this);
      p.getSymbol().setDisplace(-(n - i));
    }

    this.frameTop = LINK_DATA;
    this.currentArgs = n;
    for (Stmt s : node.getBody().getStmts()) {
      s.accept(this);
    }

        // If execution gets to the end of the body w/o 'return':
        // procedure returns normally; function returns 0.
    if (node.getReturnType() == TypeKind.VOID) {
      emit(RETURN, 0, 0, n);
    } else {
      emit(LOADL, 0, 0, 0);
      emit(RETURN, 1, 0, n);
    }
    return null;
  }

  @Override
  public Void visitParam(Param node) {
    checkType(node.getType(), node.getLine(), "parâmetro '" + node.getName() + "'");
    return null;
  }

  @Override
  public Void visitBlock(Block node) {
    int saved = this.frameTop;
    for (Stmt s : node.getStmts()) {
      s.accept(this);
    }
    int locals = this.frameTop - saved;
    if (locals > 0) {
      emit(POP, 0, 0, locals);
    }
    this.frameTop = saved;
    return null;
  }

  // commands

  @Override
  public Void visitAssign(Assign node) {
    node.getValue().accept(this);
    Symbol s = node.getTarget().getDeclaration();
    emit(STORE, 1, register(s), s.getDisplace());
    return null;
  }

  @Override
  public Void visitCallStmt(CallStmt node) {
    node.getCall().accept(this);
    Symbol s = node.getCall().getCallee().getDeclaration();
    if (s.getType() != Type.VOID) {
      emit(POP, 0, 0, 1); // funtion as command: value is discarded
    }
    return null;
  }

  @Override
  public Void visitIf(If node) {
    node.getCond().accept(this);
    int jumpElse = emit(JUMPIF, 0, CB, 0); // false: goes to else
    node.getThenBranch().accept(this);
    if (node.hasElse()) {
      int jumpEnd = emit(JUMP, 0, CB, 0);
      patch(jumpElse, here());
      node.getElseBranch().accept(this);
      patch(jumpEnd, here());
    } else {
      patch(jumpElse, here());
    }
    return null;
  }

  @Override
  public Void visitWhile(While node) {
    int start = here();
    node.getCond().accept(this);
    int jumpEnd = emit(JUMPIF, 0, CB, 0);
    node.getBody().accept(this);
    emit(JUMP, 0, CB, start);
    patch(jumpEnd, here());
    return null;
  }

  @Override
  public Void visitReturn(Return node) {
    int args = this.currentArgs; // RRETURN operand 'd': words to pop out
    if (node.hasValue()) {
      node.getValue().accept(this);
      emit(RETURN, 1, 0, args);
    } else {
      emit(RETURN, 0, 0, args);
    }
    return null;
  }

  // exmpressions

  @Override
  public Void visitIntLit(IntLit node) {
    int value = 0;
    try {
      value = Integer.parseInt(node.getLexeme());
      if (value > MAX_INT) {
        error(node.getLine(), "literal inteiro " + value + " fora do intervalo da TAM (máximo " + MAX_INT + ")");
      }
    } catch (NumberFormatException e) {
      error(node.getLine(), "literal inteiro inválido: " + node.getLexeme());
    }
    emit(LOADL, 0, 0, value);
    return null;
  }

  @Override
  public Void visitDoubleLit(DoubleLit node) {
    error(node.getLine(), "tipo 'double' não suportado pelo alvo TAM (literal)");
    emit(LOADL, 0, 0, 0);
    return null;
  }

  @Override
  public Void visitBoolLit(BoolLit node) {
    emit(LOADL, 0, 0, node.isValue() ? 1 : 0);
    return null;
  }

  @Override
  public Void visitCharLit(CharLit node) {
    emit(LOADL, 0, 0, decodeChar(node.getLexeme()));
    return null;
  }

  @Override
  public Void visitStringLit(StringLit node) {
    error(node.getLine(), "tipo 'string' não suportado pelo alvo TAM (literal)");
    emit(LOADL, 0, 0, 0);
    return null;
  }

  // Lexem with quotes: 'a', '\n', '\t', '\\', '\''
  private static int decodeChar(String lexeme) {
    String body = lexeme.substring(1, lexeme.length() - 1);
    if (body.length() == 2 && body.charAt(0) == '\\') {
      return switch (body.charAt(1)) {
        case 'n' -> '\n';
        case 't' -> '\t';
        case '\\' -> '\\';
        case '\'' -> '\'';
        default -> body.charAt(1);
      };
    }
    return body.isEmpty() ? 0 : body.charAt(0);
  }

  @Override
  public Void visitId(Id node) {
    Symbol s = node.getDeclaration();
    emit(LOAD, 1, register(s), s.getDisplace());
    return null;
  }

  @Override
  public Void visitUnary(Unary node) {
    node.getOperand().accept(this);
    primitive(node.getOperator() == Op.NOT ? NOT : NEG);
    return null;
  }

  @Override
  public Void visitBin(Bin node) {
    Op op = node.getOperator();

    // && e || with short-circuit
    if (op == Op.AND) {
      node.getLeftOperand().accept(this);
      int jumpFalse = emit(JUMPIF, 0, CB, 0); // left false: result is false
      node.getRightOperand().accept(this);
      int jumpEnd = emit(JUMP, 0, CB, 0);
      patch(jumpFalse, here());
      emit(LOADL, 0, 0, 0);
      patch(jumpEnd, here());
      return null;
    }
    if (op == Op.OR) {
      node.getLeftOperand().accept(this);
      int jumpTrue = emit(JUMPIF, 1, CB, 0); // left true: result is true
      node.getRightOperand().accept(this);
      int jumpEnd = emit(JUMP, 0, CB, 0);
      patch(jumpTrue, here());
      emit(LOADL, 0, 0, 1);
      patch(jumpEnd, here());
      return null;
    }

    node.getLeftOperand().accept(this);
    node.getRightOperand().accept(this);
    switch (op) {
      case ADD -> primitive(ADD);
      case SUB -> primitive(SUB);
      case MUL -> primitive(MULT);
      case DIV -> primitive(DIV);
      case LT -> primitive(LT);
      case LE -> primitive(LE);
      case GT -> primitive(GT);
      case GE -> primitive(GE);
      case EQ -> {
        emit(LOADL, 0, 0, 1); // eq/ne from TAM recieves the size (1 word)
        primitive(EQ);
      }
      case NE -> {
        emit(LOADL, 0, 0, 1);
        primitive(NE);
      }
      default -> throw new IllegalStateException("operador binário inesperado: " + op);
    }
    return null;
  }

  @Override
  public Void visitCall(Call node) {
    for (Expr arg : node.getArgs()) {
      arg.accept(this);
    }
    Symbol s = node.getCallee().getDeclaration();
    if (s.isBuiltin()) {
      switch (s.getName()) {
        case "putint" -> primitive(PUTINT);
        case "putchar" -> primitive(PUT);
        case "puteol" -> primitive(PUTEOL);
        default -> throw new IllegalStateException("primitiva desconhecida: " + s.getName());
      }
    } else {
      Integer address = this.entry.get(s.getDeclaration() instanceof FuncDecl f ? f.getSymbol() : s);
      if (address == null) {
        error(node.getLine(), "chamada a '" + s.getName() + "' antes de sua geração");
        address = 0;
      }
      emit(CALL, SB, CB, address);
    }
    return null;
  }
}
