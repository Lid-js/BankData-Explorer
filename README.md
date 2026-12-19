# BankData Explorer

Aplicação de console em Java 21 para consultar saldos e indicadores trimestrais do IF.Data. As bases completas estão em dados/silver e dados/gold. Não é necessário instalar Python, DuckDB ou Maven na máquina de apresentação.

## Iniciar no Windows

Abra o PowerShell na raiz deste projeto, com java e javac do JDK 21 no PATH.

```powershell
.\executar.cmd
```

O inicializador compila os fontes antes de abrir o menu. Para executar manualmente no PowerShell, use os mesmos passos abaixo.

```powershell
javac --release 21 -encoding UTF-8 -cp "lib/*" -d target/classes (Get-ChildItem src/main/java/explorer/*.java).FullName
java -cp "target/classes;lib/*" explorer.BankDataExplorer
```

O pom.xml permite importar o projeto como Maven na IDE. O comando acima utiliza os JARs locais. A raiz do projeto deve ser o diretório de trabalho. O DuckDB JDBC inclui código nativo, por isso o ambiente precisa ser compatível com o driver. Testado com Temurin 21 em Windows.

## Primeira consulta

1. Escolha 1. Digite 202106 e 202606. Pressione Enter para selecionar pelo nome ou ranking.
2. A lista inicial mostra os dez maiores bancos (B1, B2 e B4) por ativo total no último trimestre escolhido. Digite 1,2,3,4,5 e pressione Enter. Confira as marcas [X] e pressione Enter novamente para concluir. Os bancos ficam fixos ao longo da série.
3. Para buscar outros bancos, digite o nome ou parte dele, sem precisar de acentos. Digite o número exibido para marcar ou desmarcar. A seleção permanece entre pesquisas. Use * para revisar as marcadas, + para voltar ao ranking ou 0 para cancelar.
4. Selecione as variáveis por número (por exemplo 1,3). Cada variável gera uma consulta. Por último, dê um nome à consulta, por exemplo “Lucro líquido dos cinco maiores bancos”, ou pressione Enter para aceitar o nome sugerido a partir das escolhas. A descrição é opcional. Confirme com s e use 4 para escolher o título pelo número da lista (0 para voltar). Ao fim de cada execução bem-sucedida, o programa pergunta se deseja exportar o resultado para CSV. Use 6 → 1 para salvar e 6 → 2 para carregar o catálogo. O CSV contém nome e identificadores. O catálogo anterior com idEntidade individual também é aceito.
5. Para selecionar um grupo inteiro, escolha 2 na pergunta sobre instituições. Digite o tipo mostrado na lista, por exemplo B4. Marque por números ou use T para marcar o grupo inteiro, inclusive páginas e nomes fora do filtro. L limpa a seleção. A lista mostra até 30 instituições por página, em duas colunas. Use > e < para navegar, + para restaurar a lista e Enter para confirmar. Os integrantes do trimestre final ficam fixos durante a consulta. A confirmação salva a consulta automaticamente.

## Dados e dependências

- [Especificação e rastreabilidade](BankData-Explorer.md) e [origem das bases](ORIGEM_DADOS.md).
- [DuckDB JDBC 1.4.3.0](https://repo.maven.apache.org/maven2/org/duckdb/duckdb_jdbc/1.4.3.0/) e [Jackson 2.18.6](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/) em lib. O arquivo lib/SHA256.txt registra os hashes das cópias locais.
- Dados gerados durante o uso ficam em dados/consultas.json, dados/historico.txt e nos CSVs exportados, nomeados com código, título, data e hora da consulta (por exemplo dados/CT0002 - Lucro do BNDES - 17-12-2026 22h24m05s.csv). O catálogo é carregado ao iniciar e salvo após cadastro, exclusão e execução bem-sucedida. Aguarde a mensagem de confirmação antes de interromper o programa. Se a leitura falhar, a gravação é bloqueada para preservar o arquivo. O histórico registra as tentativas de execução de consultas cadastradas.
- A tela e o CSV apresentam os indicadores percentuais em % (no CSV, com o sinal %, por exemplo 3,85%, para o Excel reconhecer o número como percentual). O CSV é gravado em UTF-8 com BOM, para o Excel exibir os acentos, e usa separador ponto e vírgula, vírgula decimal e vazio para ausências. Os saldos mantêm a escala de origem.


## Verificação realizada em 17/12/2026

Compilação com javac 21 e inicialização por executar.cmd confirmadas. Em diretório de teste independente, a consulta de ativo da Caixa retornou 1460364090310.61 e 1485073306567.45 nos períodos 202106 e 202109. O ROE mostrou 36,65% e 15,21%. Exportação CSV e escrita do histórico concluídas. Para 00000208 em 200003, o ROE ausente gerou a exceção prevista e o menu continuou. Após reiniciar o processo, o catálogo JSON restaurou as consultas e uma nova execução de ROE teve sucesso. Os arquivos gerados no ensaio ficaram fora do catálogo do usuário.
 
## Lucro líquido trimestral

No cadastro contábil, informe o período 202106 a 202606, procure BNDES na seleção e escolha 3 para lucro líquido. No fim, use o título Lucro Líquido do BNDES ou aceite o nome sugerido. Confira a prévia antes de confirmar.

## Estimar intervalo do ROE (Exercício 3)

Use a opção 7. Informe o nome do banco e cole os ROEs trimestrais em %, do mais antigo para o mais recente, separados por ponto e vírgula (por exemplo 21,4; 20,8; 24,0). Uma linha copiada do Excel também é aceita. O programa mostra o ROE médio, o desvio-padrão e a estimativa intervalar de 95% do ROE médio (intervalo de confiança). Com até 30 graus de liberdade usa o t de Student; acima disso, z = 1,96. O banco é classificado primeiro pela tendência, comparando a média da primeira metade dos trimestres com a da segunda (em queda ou em alta se a diferença for de 5 pontos ou mais), e, sem tendência, pelo desvio-padrão (estável até 3 p.p., moderado até 7 p.p., volátil acima disso). As faixas são ilustrativas, não critérios oficiais. Digite FIM no nome do banco para encerrar e ver o resumo. A classe IntervaloRoe também pode ser executada sozinha: java -cp "target/classes;lib/*" explorer.IntervaloRoe.

## Excluir uma consulta

Carregue o catálogo salvo com 6 → 2 se necessário. Use 3, informe o número da lista ou o código, confira os dados e confirme com s. A exclusão confirmada é salva automaticamente. Use 5 → 1 para filtrar, 5 → 2 para consultar o resumo com a consulta mais utilizada ou 5 → 3 para ver as últimas execuções, lidas de dados/historico.txt.

## Tipos de consolidado e testes do AT

No cadastro de consulta contábil ou de indicador, escolha Grupo por TCB após informar o intervalo. O menu apresenta código, significado e contagem de IdEntidade. O total de bancos soma B1, B2 e B4. Referência: [Metodologia SCR.data do Banco Central, seção 4.a](https://www.bcb.gov.br/content/estabilidadefinanceira/scr/scr_data_metodologia.pdf).

Na tela, saldos contábeis e lucro trimestral aparecem em R$ bilhões com duas casas decimais. O CSV mantém os valores originais para análise.

No IntelliJ, abra DemonstracaoAT.java e execute seu main. Pelo terminal, após compilar os fontes, use java -cp "target/classes;lib/*" explorer.DemonstracaoAT. O teste grava dados/demonstracao-at.json, separado de consultas.json. As execuções seguintes substituem somente o arquivo de demonstração. O menu principal continua em BankDataExplorer.java.
