package language.ast;

import java.util.List;

import language.symbols.Symbol;
import language.visitor.Visitor;

public final class FuncDecl extends Node {
  private final TypeKind returnType;
  private final String name;
  private final List<Param> params;
  private final Block body;
  private Symbol symbol = null;

  public FuncDecl(TypeKind returnType, String name, List<Param> params, Block body,
      int line, int col) {
    super(line, col);
    this.returnType = returnType;
    this.name = name;
    this.params = params;
    this.body = body;
  }

  public TypeKind getReturnType() {
    return this.returnType;
  }

  public String getName() {
    return this.name;
  }

  public List<Param> getParams() {
    return this.params;
  }

  public Block getBody() {
    return this.body;
  }

  public Symbol getSymbol() {
    return this.symbol;
  }

  public void setSymbol(Symbol symbol) {
    this.symbol = symbol;
  }

  @Override
  public <T> T accept(Visitor<T> visitor) {
    return visitor.visitFuncDecl(this);
  }
}
