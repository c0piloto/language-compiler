#!/usr/bin/env zsh
# Compila todos os .txt de uma pasta e executa na TAM os que compilam.
# Uso: test/entrega/todos.zsh [pasta] [caminho/Triangle-2.1.jar]
cd "${0:A:h}/../.." || exit 2

dir=${1:-test/entrega}
JAR=${2:-${TRIANGLE_JAR:-../triangle/Triangle-2.1.jar}}
[[ -f $JAR ]] || { echo "Triangle-2.1.jar não encontrado em: $JAR"; exit 2 }

[[ -d out ]] || { mkdir out && javac -d out $(find src -name '*.java') || exit 2 }

tmp=$(mktemp -d)
for f in $dir/*.txt; do
  nome=${f:t:r}
  echo "===== $nome"
  if NO_COLOR=1 java -cp out language.Main $f -o $tmp/$nome.tam > $tmp/$nome.log 2>&1; then
    java -cp $JAR TAM.Interpreter $tmp/$nome.tam | grep -vE '^\*+ TAM Interpreter|^Program has'
  else
    sed -n '/\[ERRO\]/,/^----/p' $tmp/$nome.log
  fi
done
rm -rf $tmp
