package language.ast;

import language.symbols.Symbol;
import language.visitor.Visitor;

public final class VarDecl extends Stmt {
  private TypeKind type;
  private String name;
  private Expr init;
  private Symbol symbol = null;

  public VarDecl(TypeKind type, String name, Expr init, int line, int col) {
    super(line, col);
    this.type = type;
    this.name = name;
    this.init = init;
  }

  public TypeKind getType() {
	return this.type;
  }

  public String getName() {
	return this.name;
  }

  public Expr getInit() {
	return this.init;
  }

  
  public boolean hasInit() {
    return this.init != null;
  }
  
  public Symbol getSymbol() {
    return this.symbol;
  }

  public void setSymbol(Symbol symbol) {
    this.symbol = symbol;
  }

  @Override
  public <T> T accept(Visitor<T> visitor) {
    return visitor.visitVarDecl(this);
  }

}
