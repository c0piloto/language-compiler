#!/usr/bin/env zsh
# Testes do compilador, a partir da raiz do projeto.
#
#   ./testar.zsh                  tudo, mostrando cada passo (fonte, fases, código TAM, execução)
#   ./testar.zsh -q               tudo, só uma linha por teste
#   ./testar.zsh ok_funcao        só os programas indicados (sem os unitários)
#   ./testar.zsh -j caminho.jar   jar do Triangle (padrão: $TRIANGLE_JAR ou ../triangle/Triangle-2.1.jar)
#
# Por programa test/programas/NOME.txt: compila (Main --asm); se compilou, executa o .tam na TAM e compara
# a saída com test/esperado/NOME.txt; se foi rejeitado, compara as mensagens de erro com o mesmo arquivo.
cd "${0:A:h}" || exit 2

JAR=${TRIANGLE_JAR:-../triangle/Triangle-2.1.jar}
quieto=0
nomes=()
while (( $# )); do
  case $1 in
    -q|--quieto) quieto=1 ;;
    -j|--jar)    JAR=$2; shift ;;
    *.jar)       JAR=$1 ;;
    -h|--help)   sed -n '2,9p' $0 | sed 's/^# \{0,1\}//'; exit 0 ;;
    *)           nomes+=(${${1:t}%.txt}) ;;
  esac
  shift
done

if [[ -t 1 ]]; then
  B=$'\e[1m'; D=$'\e[2m'; G=$'\e[32m'; R=$'\e[31m'; Y=$'\e[33m'; C=$'\e[36m'; N=$'\e[0m'
else
  B=; D=; G=; R=; Y=; C=; N=; export NO_COLOR=1
fi

secao() { (( quieto )) || printf '\n%s%s%s\n' "$B" "$1" "$N" }
regua() { (( quieto )) || printf '%s%s%s\n' "$D" "────────────────────────────────────────────────────────────" "$N" }
cmd()   { (( quieto )) || printf '%s$ %s%s\n' "$D" "$*" "$N" }

falhou=0; ok=0; ruim=0; pulados=0

# ------------------------------------------------------------------ compilação
secao "== Compilação"
cmd "javac -d out \$(find src -name '*.java')"
rm -rf out && mkdir -p out/tam
javac -d out $(find src -name '*.java') || exit 2
cmd "javac -cp out -d out test/OperatorTableTest.java test/language/symbols/SymbolTableTest.java"
javac -cp out -d out test/OperatorTableTest.java test/language/symbols/SymbolTableTest.java || exit 2

# ------------------------------------------------------------------ unitários
if (( ! $#nomes )); then
  secao "== Testes unitários"
  for t in language.symbols.SymbolTableTest OperatorTableTest; do
    cmd "java -cp out $t"
    saida=$(java -cp out $t 2>&1); rc=$?
    (( quieto )) || print -r -- "$saida" | sed 's/^/    /'
    if (( rc == 0 )); then echo "${G}OK${N}      $t"; (( ok++ )); else echo "${R}FALHOU${N}  $t"; (( ruim++ )); fi
  done
fi

# ------------------------------------------------------------------ programas
secao "== Programas (test/programas -> test/esperado)"
tmp=$(mktemp -d)
for f in test/programas/*.txt; do
  nome=${f:t:r}
  (( $#nomes )) && (( ! ${nomes[(Ie)$nome]} )) && continue

  if (( ! quieto )); then
    echo; regua
    echo "${B}▶ $nome${N}  ${D}($f)${N}"
    regua
    echo "${C}[fonte]${N}"
    awk '{ printf "  %3d  %s\n", NR, $0 }' $f
    echo
    echo "${C}[compilador]${N}"
    cmd "java -cp out language.Main $f --ast --asm -o out/tam/$nome.tam"
  fi

  java -cp out language.Main $f --ast --asm -o out/tam/$nome.tam > $tmp/$nome.log 2>&1; rc=$?
  (( quieto )) || sed 's/^/  /' $tmp/$nome.log

  esperado=$(<test/esperado/$nome.txt)
  if (( rc == 0 )); then
    tipo="executado"
    if [[ ! -e $JAR ]]; then
      echo "${Y}PULADO${N}  $nome (Triangle-2.1.jar não encontrado em $JAR)"; (( pulados++ )); continue
    fi
    if (( ! quieto )); then
      echo; echo "${C}[execução na TAM]${N}"
      cmd "java -cp $JAR TAM.Interpreter out/tam/$nome.tam"
    fi
    java -cp $JAR TAM.Interpreter out/tam/$nome.tam > $tmp/$nome.run 2>&1
    (( quieto )) || sed 's/^/  /' $tmp/$nome.run
    obtido=$(grep -vE '^\*+ TAM Interpreter|^Program has|^Picked up' $tmp/$nome.run)
  else
    tipo="rejeitado"
    obtido=$(sed 's/\x1b\[[0-9;]*m//g' $tmp/$nome.log | grep -E '^         ' | sed 's/^ *//')
  fi

  (( quieto )) || echo
  if [[ $obtido == $esperado ]]; then
    printf '%sOK%s      %-24s (%s)\n' "$G" "$N" $nome $tipo; (( ok++ ))
  else
    printf '%sFALHOU%s  %-24s (%s)\n' "$R" "$N" $nome $tipo; (( ruim++ ))
    echo "--- esperado:"; print -r -- "$esperado"
    echo "--- obtido:";   print -r -- "$obtido"
  fi
done
rm -rf $tmp

echo; regua
printf '%s%d ok, %d falhou, %d pulado(s)%s\n' "$B" $ok $ruim $pulados "$N"
if (( ruim )); then echo "${R}HOUVE FALHAS${N}"; exit 1; fi
echo "${G}TUDO PASSOU${N}"
