#!/usr/bin/env zsh
# Monta a entrega enxuta em ../entrega/language-compiler (+ .zip). Rode na raiz do repositório.
cd "${0:A:h}" || exit 2

dest=../entrega/language-compiler
rm -rf ../entrega
mkdir -p $dest/test/programas $dest/test/esperado $dest/test/language/symbols $dest/docs

# ---------- código, licença e documentação
cp -r src $dest/
cp LICENSE .gitignore $dest/
cp ast-design.md escopo-design.md especificacao-lexica.md gramatica-first-follow.md log-uso-ia.md $dest/docs/
cp README.md $dest/README.md
cp test/OperatorTableTest.java $dest/test/
cp test/language/symbols/SymbolTableTest.java $dest/test/language/symbols/

# ---------- programas de teste (12): 3 executam na TAM, 9 são rejeitados
P=$dest/test/programas
cp test/entrega/variaveis.txt                       $P/ok_variaveis.txt
cp test/entrega/funcao.txt                          $P/ok_funcao.txt
cp test/entrega/erro_lexico.txt                     $P/erro_lexico.txt
cp test/entrega/erro_sintatico.txt                  $P/erro_sintatico.txt
cp test/entrega/erro_semantico.txt                  $P/erro_escopo_tipo.txt
cp test/entrega/nao_suportado.txt                   $P/erro_alvo_tam.txt
cp test/regressao/cp4/programas/redeclaracao.txt    $P/erro_redeclaracao.txt
cp test/regressao/cp4/programas/uso_apos_bloco.txt  $P/erro_uso_apos_bloco.txt
cp test/programas/chamada_aridade.txt               $P/erro_chamada_aridade.txt
cp test/programas/return_incompativel.txt           $P/erro_return.txt
cp test/programas/d7_mutua.txt                      $P/erro_mutua.txt

cat > $P/ok_controle.txt <<'EOF'
int g = 2;
int h = g * 5;

int f(int x) {
    int y = x + g;
    {
        int y = 100;
        x = x + y;
    }
    return x + y;
}

bool t() {
    putchar('T');
    return True;
}

bool fl() {
    putchar('F');
    return False;
}

void main() {
    putint(h);
    puteol();
    putint(f(1));
    puteol();
    bool a = fl() && t();
    bool b = t() || fl();
    bool c = fl() || t();
    puteol();
    putint(f(2) * 2 - f(1));
    puteol();
    int i = 0;
    int s = 0;
    while (i < 5) {
        int k = i * i;
        if (k == 4) {
            s = s + 100;
        } else if (k > 4) {
            s = s + k;
        } else {
            s = s + 1;
        }
        i = i + 1;
    }
    putint(s);
    puteol();
    putchar('\n');
    if (1 != 2) { putint(9); }
}
EOF

# ---------- saídas esperadas
E=$dest/test/esperado
printf '11\n-1\nA\n1\n-3\n'               > $E/ok_variaveis.txt
printf '5\n120\n*****\n7\n'                > $E/ok_funcao.txt
printf '10\n104\nFTFT\n108\n127\n\n9\n'    > $E/ok_controle.txt

cat > $E/erro_lexico.txt <<'EOF'
Lexical error [2:19]: Character not in alphabet: '@'
EOF
cat > $E/erro_sintatico.txt <<'EOF'
Syntax error 3:5 expected [EQ, LT, LE, GT, GE, NE, PLUS, MINUS, STAR, SLASH, AND, OR, RPAREN, COMMA, SEMICOLON], found IDENTIFIER ('putint')
Syntax error 3:13 expected [SEMICOLON], found RPAREN (')')
Syntax error 3:13 expected [IDENTIFIER, KW_INT, KW_DOUBLE, KW_BOOL, KW_CHAR, KW_STRING, KW_VOID, KW_RETURN, KW_IF, KW_WHILE, LBRACE, RBRACE], found RPAREN (')')
EOF
cat > $E/erro_escopo_tipo.txt <<'EOF'
linha 8: 'y' não declarado
linha 6: inicializador de 'x': esperado int, veio bool
linha 7: inicializador de 'b': esperado bool, veio int
EOF
cat > $E/erro_alvo_tam.txt <<'EOF'
linha 2: tipo 'double' não suportado pelo alvo TAM (variável 'd')
linha 2: tipo 'double' não suportado pelo alvo TAM (literal)
linha 3: tipo 'string' não suportado pelo alvo TAM (variável 's')
linha 3: tipo 'string' não suportado pelo alvo TAM (literal)
EOF
cat > $E/erro_redeclaracao.txt <<'EOF'
linha 3: 'a' já declarado neste escopo (linha 2)
EOF
cat > $E/erro_uso_apos_bloco.txt <<'EOF'
linha 5: 'z' não declarado
EOF
cat > $E/erro_chamada_aridade.txt <<'EOF'
linha 5: 'soma' espera 2 argumento(s), recebeu 1
linha 6: 'soma' espera 2 argumento(s), recebeu 3
EOF
cat > $E/erro_return.txt <<'EOF'
linha 2: 'return' em 'f': esperado int, veio bool
linha 5: 'return' com valor em procedimento 'p'
linha 11: 'return' sem valor em função 'h' que retorna int
EOF
cat > $E/erro_mutua.txt <<'EOF'
linha 2: 'impar' não declarado
EOF

# ---------- executor de testes, na raiz (modelo-testar.zsh)
cp modelo-testar.zsh $dest/testar.zsh
chmod +x $dest/testar.zsh

# ---------- README: seção do CP6 e como testar (só se ainda não existir)
if ! grep -q '^#\+ CP6' README.md; then
cat >> $dest/README.md <<'EOF'

# CP6 — Geração de código (TAM)

Fase 5 do `Main`, só roda se não houve erro nas fases 1 a 4. `language.visitor.CodeGenerator` é mais um `Visitor` e escreve um `.tam` que o `TAM.Interpreter` (Triangle-2.1.jar) executa.

## Alvo e decisões

- Todo valor ocupa uma palavra da TAM: `int`, `bool` (0/1) e `char` (código do caractere).
- `double` e `string` não existem na TAM: usá-los gera erro de geração (`tipo 'double' não suportado pelo alvo TAM`) e nenhum `.tam` é escrito.
- Inteiros vão de 0 a 32767 (`Machine.maxintRep`); literal maior é erro de geração.
- `&&` e `||` têm curto-circuito (código com `JUMPIF`).
- Sem I/O na linguagem, `putint(int)`, `putchar(char)` e `puteol()` são procedimentos predeclarados no escopo global (`IdentificationPass`) e viram `CALL` às primitivas `putint`, `put` e `puteol`.
- Função que chega ao fim do corpo sem `return` (a linguagem não tem análise de fluxo) retorna 0.
- É preciso existir `void main()`; o programa começa inicializando as globais e chama `main`.

## Leiaute

- Globais: a partir de `SB`, em ordem de declaração.
- Quadro de função: parâmetros em `LB-n..LB-1`, dados de ligação em `LB+0..2`, locais a partir de `LB+3`. Não há função aninhada, então o static link de toda chamada é `SB`.
- Cada bloco desempilha suas locais ao terminar. `RETURN` desempilha o quadro e os argumentos.
- `Symbol.displace` guarda o deslocamento; `VarDecl`, `Param` e `FuncDecl` guardam o seu `Symbol`.

## Como rodar e testar

O `Triangle-2.1.jar` fica fora do projeto (a licença proíbe redistribuir), em `../triangle/Triangle-2.1.jar`.

    javac -d out $(find src -name '*.java')
    java -cp out language.Main programa.txt [--asm] [-o saida.tam]
    java -cp ../triangle/Triangle-2.1.jar TAM.Interpreter saida.tam
    ./testar.zsh          # todos os testes, a partir da raiz

Os programas de `test/programas` e as saídas esperadas (`test/esperado`) são 3 programas que executam na TAM e 9 que o compilador rejeita (erro léxico, sintático, de escopo, de tipo e de geração).
EOF
fi

# ---------- zip e árvore final
(cd ../entrega && 7z a -tzip -mx=9 language-compiler.zip language-compiler -xr'!*.class' -xr'!out' -xr'!*.tam' > /dev/null)
echo "Entrega montada em: ${dest:A}"
echo "Zip:                ${dest:A}.zip"
if (( $+commands[eza] )); then eza --tree $dest; else find $dest | sort; fi

# ---------- Triangle (fica ao lado da entrega, fora do zip: a licença proíbe redistribuir) e testes
jar=../triangle/Triangle-2.1.jar
if [[ -f $jar ]]; then
  mkdir -p ../entrega/triangle
  cp $jar ../entrega/triangle/
  echo; echo "== Rodando os testes da entrega (inclui execução na TAM)"
  (cd $dest && ./testar.zsh -q) || exit 1
else
  echo "AVISO: $jar não encontrado; os testes na TAM não foram executados" >&2
fi
