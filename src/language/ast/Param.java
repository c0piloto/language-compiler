package language.ast;

import language.symbols.Symbol;
import language.visitor.Visitor;

public final class Param extends Node {
  private final TypeKind type;
  private final String name;
  private Symbol symbol = null;

  public Param(TypeKind type, String name, int line, int col) {
    super(line, col);
    this.type = type;
    this.name = name;
  }

  public TypeKind getType() {
    return this.type;
  }

  public String getName() {
    return this.name;
  }

  public Symbol getSymbol() {
    return this.symbol;
  }

  public void setSymbol(Symbol symbol) {
    this.symbol = symbol;
  }

  @Override
  public <T> T accept(Visitor<T> visitor) {
    return visitor.visitParam(this);
  }
}
