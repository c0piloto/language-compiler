#!/usr/bin/env zsh
# Compila os programas de test/entrega, roda os .tam no TAM.Interpreter e compara com test/entrega/esperado.
# Uso: test/entrega/rodar.zsh [caminho/para/Triangle-2.1.jar]
cd "${0:A:h}/../.." || exit 2

JAR=${1:-${TRIANGLE_JAR:-../triangle/Triangle-2.1.jar}}
[[ -f $JAR ]] || { echo "Triangle-2.1.jar não encontrado em: $JAR"; exit 2 }

rm -rf out && mkdir out
javac -d out $(find src -name '*.java') || exit 2

tmp=$(mktemp -d)
falhou=0

# programas válidos: gera o .tam, executa e compara a saída
for nome in variaveis funcao; do
  NO_COLOR=1 java -cp out language.Main test/entrega/$nome.txt -o $tmp/$nome.tam > /dev/null || { echo "FALHOU  $nome (compilação)"; falhou=1; continue }
  # $(...) descarta as linhas em branco do fim; só o banner e a mensagem final da TAM são filtrados
  obtido=$(java -cp $JAR TAM.Interpreter $tmp/$nome.tam | grep -vE '^\*+ TAM Interpreter|^Program has')
  esperado=$(<test/entrega/esperado/$nome.txt)
  if [[ $obtido == $esperado ]]; then
    echo "OK      $nome"
  else
    echo "FALHOU  $nome"
    echo "--- esperado:"; print -r -- "$esperado"
    echo "--- obtido:";   print -r -- "$obtido"
    falhou=1
  fi
done

# programas com erro: o compilador deve terminar com código 1 e não gerar .tam
for nome in erro_lexico erro_sintatico erro_semantico nao_suportado; do
  NO_COLOR=1 java -cp out language.Main test/entrega/$nome.txt -o $tmp/$nome.tam > /dev/null
  if [[ $? -eq 1 && ! -e $tmp/$nome.tam ]]; then
    echo "OK      $nome (rejeitado)"
  else
    echo "FALHOU  $nome (deveria ser rejeitado)"; falhou=1
  fi
done

rm -rf $tmp
exit $falhou
