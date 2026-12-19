# BankData Explorer • Especificação funcional e orientada a objetos

Versão 0.1 com DuckDB JDBC e bases completas • Java 21

## 1. Problema e decisão de escopo

Um analista quer consultar uma série trimestral e repetir a consulta após uma atualização da base, sem escrever SQL. Um pesquisador quer saber qual recorte produziu a série e reconhecer lacunas. A proposta desenvolve a interface de consulta sugerida no Artigo 1 da tese, pp. 30–32 (PDF, pp. 32–34).

A unidade de trabalho é uma consulta salva. Cada consulta seleciona **uma ou mais instituições selecionadas pelo nome, uma variável e um intervalo trimestral fechado**. Duas consultas podem ter os mesmos parâmetros e objetivos distintos. Cada uma recebe um código único. Uma consulta pode ser executada muitas vezes. A base de origem é somente leitura.

Exemplo de pergunta de negócio — Como evoluiu o ROE da Caixa entre 2021T2 e 2021T3, quando o código cadastral mudou?

## 2. Fluxo do usuário e critérios de aceite

| Menu | Ação e resultado esperado |
|---|---|
| 1. Nova consulta contábil | Marcar instituições pelo nome, período, conta normalizada, título e descrição. Mostrar prévia e gerar código CT0001, CT0002 etc. |
| 2. Nova consulta de indicador | Mesmo fluxo com indicador da Gold e código IN0001, IN0002 etc. |
| 3. Listar e localizar | Mostrar código, título, tipo, instituição, variável e período. Buscar por código normalizado e mostrar linha e coluna do índice. |
| 4. Executar | Selecionar código, validar cobertura, apresentar série ordenada, informar ausências, registrar tentativa e atualizar o número de sucessos. |
| 5. Filtrar | Aplicar separadamente critérios de variável e de duração mínima. Exibir lista vazia com mensagem quando não houver resultados. |
| 6. Resumo | Mostrar total cadastrado, quantidade de cada subtipo e totais por variável. |
| 7. Destaque | Apresentar a consulta com mais execuções bem-sucedidas, sua variável e justificativa. Em empate escolher o menor código. Sem sucessos, informar que ainda não há destaque. |
| 8. Salvar catálogo | Gravar definições, tipos e contadores em consultas.json automaticamente após cadastro, exclusão ou execução bem-sucedida. A opção 6 → 1 permite salvar manualmente. |
| 9. Carregar catálogo | Na inicialização e em 6 → 2, ler e validar o arquivo inteiro em memória temporária. Bloquear a gravação se o arquivo existente não puder ser carregado. Se válido, substituir o catálogo e reconstruir o índice. Confirmar antes de descartar mudanças pendentes. Em erro, preservar estado. |
| 10. Exportar resultado | Ao fim de cada execução bem-sucedida, perguntar se o usuário deseja gerar o CSV com cabeçalho. A exportação não fica no menu. |
| 0. Sair | Avisar sobre alterações ainda não salvas. |

Para demonstrar a exceção, usar a própria opção 4 com uma consulta sem dados. O cadastro exige parâmetros estruturalmente válidos. A disponibilidade das observações é verificada na execução, pois a base pode mudar.

### Regras

- O usuário informa 202106 para 2021T2. Internamente, representar cada trimestre pelo último mês, como 202106. Aceitar meses 03, 06, 09 e 12. Exigir início menor ou igual ao fim e ambos dentro da janela global da base. Permitir um trimestre.
- Calcular a duração inclusiva por diferença entre índices trimestrais, com quatro trimestres por ano. Exemplo de teste — 2020T4 a 2021T1 contém dois trimestres.
- Se todos os valores estiverem ausentes, interromper a execução e lançar ConsultaSemDadosException. Com pelo menos um valor presente, retornar todos os trimestres solicitados, inclusive os ausentes. Marcar cobertura COMPLETA ou PARCIAL e informar quantos trimestres têm valor. Zero e valores negativos são observações válidas.
- Não interpolar, excluir extremos, anualizar novamente, preencher faltas com zero ou aplicar filtros da tese implicitamente. Mostrar o universo escolhido e a versão da base. Exibir o código vigente em cada competência. Comparabilidade econômica requer avaliação do usuário.
- Código de consulta é texto de seis caracteres, prefixo CT ou IN e quatro algarismos ASCII de 0001 a 9999. Remover espaços, aceitar um hífen opcional após o prefixo, converter letras para maiúsculas e validar posições sem regex. Rejeitar duplicatas após normalização, prefixo incompatível e faixa esgotada. Após recarga, gerar o próximo sufixo a partir do maior utilizado por tipo.

## 3. Dados e limites da primeira versão

As oito bases Parquet foram copiadas integralmente. Consulte [Origem dos dados](ORIGEM_DADOS.md) para conhecer os arquivos, hashes e modo de atualização. O aplicativo usa uma conexão DuckDB JDBC em memória, sem servidor. As views gold, fato e contas referenciam arquivos locais por caminhos relativos. São consultadas apenas as colunas e competências necessárias, sem carregar toda a base em objetos Java.

**Consulta contábil.** Relacionar fato_ifdata à dimensão normalizada por Conta e Relatorio. Escolher entre as 16 contas normalizadas da Silver. Cada item selecionado gera uma consulta. O usuário escolhe no submenu e informa o título no final do cadastro, com um nome sugerido a partir das escolhas. Para lucro, junho e dezembro são desacumulados usando o trimestre anterior, inclusive fora do recorte. Em quebra de perímetro, a diferença fica ausente. Usar a Gold final como calendário da entidade e associar cada saldo por CodInst e AnoMes. Rejeitar duplicidades. Uma ausência não vira zero.

**Consulta de indicador.** A Gold final fornece ROE, Liq, ALA, ROE_ano_aa, Efic, MF, DOTAT e DepTAT por IdEntidade e AnoMes. ROE e Liq são razões exibidas como percentuais. ALA é exibida em vezes. A consulta não altera a metodologia do ETL. O nome da coluna vem de uma enumeração fechada. Identificadores, competências e contas são vinculados por PreparedStatement.

**Persistência.** O catálogo JSON contém a versão da base, o tipo, os parâmetros e os contadores. O histórico TXT identifica as tentativas. O CSV inclui código da consulta, instituição, IdEntidade, período, variável e valor. Valor vazio indica ausência. A linha didática de quatro campos é exclusiva dos exercícios 4 e 5. Não há CSV de entrada.

**Limites.** Uma série por instituição da consulta. Grupos fixos por nome ou ranking do último trimestre. Rankings dinâmicos, gráficos, modelagem econométrica, fórmulas personalizadas e sincronização automática com o ETL ficam para versões futuras. A busca por nome está no cadastro. No grupo por TCB, use T para marcar todas as instituições ou selecione por número. As competências são digitadas em AAAAMM.

## 4. Modelo orientado a objetos

Cada tipo público terá arquivo próprio. Os nomes e faixas abaixo são decisões propostas para a primeira versão.

| Tipo | Estado ou operação principal | Responsabilidade |
|---|---|---|
| BankDataExplorer | main, Scanner | Exibir menu e mensagens, obter escolhas, tratar erros e controlar o ciclo do programa. |
| Consulta | codigo, titulo, descricao, idEntidade, inicio, fim, sucessos | Guardar os parâmetros comuns e calcular duração. Concreta no exercício 6, abstrata a partir do 7. |
| ConsultaContabil | conta de tipo ContaContabil | Selecionar saldos da conta normalizada e unidade monetária da fonte. |
| ConsultaIndicador | indicador de tipo Indicador | Selecionar valores prontos da Gold, preservando a unidade de cada indicador. |
| Categoria | ATIVO_TOTAL, PATRIMONIO_LIQUIDO, LUCRO_LIQUIDO, ROE, Liq, ALA | Derivada da variável escolhida, sem pergunta adicional. |
| Validavel | boolean podeExecutar(BaseDados base) | Contrato funcional para verificar a existência de dados utilizáveis. |
| FiltroConsulta | boolean aceita(Consulta consulta) | Contrato para critérios de seleção de consultas cadastradas. |
| BaseDados | cadastro histórico, saldos e indicadores | Ler as bases e oferecer busca por entidade, período e variável. Centralizar correspondência histórica e seleção dos valores. |
| Catalogo | List<Consulta>, String[][] indice | Cadastrar, garantir unicidade, localizar, contar por variável, filtrar, resumir e determinar destaque. |
| ServicoConsulta | executar(Consulta, BaseDados) | Aplicar validação, lançar exceção de negócio, obter série, calcular cobertura e incrementar sucessos. |
| ConsultaSemDadosException | extends Exception | Informar instituição, variável e intervalo sem dados disponíveis. |
| Codigos | separarCampos, normalizar, validar | Tratar linhas didáticas e códigos unitários ou em lote. |
| Catalogo (persistência) | salvar, carregar | Persistir e reconstruir os dois subtipos usando Jackson. |
| ServicoConsulta (histórico) | registrar | Acrescentar uma linha por tentativa usando try-with-resources. |
| ServicoConsulta.Resultado | exportar | Gravar o resultado e preservar valores ausentes. |

### Contratos e relações

- Consulta implementa Validavel e deixa podeExecutar abstrato para as duas subclasses. Assim o serviço aceita Consulta diretamente. As implementações concretas devem fornecer a regra própria.
- Método abstrato da classe mãe — List<Ponto> obterSerie(BaseDados base). A consulta contábil resolve o código vigente por competência e consulta saldos da conta. A consulta de indicador lê a coluna escolhida por IdEntidade e competência. O método devolve uma série com os períodos solicitados.
- Regra de podeExecutar — para conta, existir vínculo cadastral inequívoco e saldo presente em pelo menos um trimestre. Para indicador, existir pelo menos uma observação não nula do indicador selecionado. Compartilhar os métodos de seleção da BaseDados entre validação e leitura. Impedir duplicidades ao carregar a base.
- Demonstração do exercício 8 — List<Validavel> com as duas consultas e uma lambda sem estado que verifica se a base contém competências cadastradas. Invocar podeExecutar em todos os elementos. A lambda é uma checagem geral, não uma terceira consulta persistida.
- Consulta encapsula atributos privados e oferece construtor, getters e resumo textual. O setter booleano de sucessos aceita inteiros não negativos e preserva o valor anterior em caso de rejeição. O menu não edita esse contador. O serviço o incrementa somente após sucesso. Contar tentativas separadamente no finally.
- Records implementados — Consulta.Dados e Consulta.Ponto guardam parâmetros e observações. ServicoConsulta.Resultado reúne consulta, série e quantidade presente. Catalogo.Arquivo, Resumo e Destaque representam a persistência e os relatórios.
- O índice é derivado da coleção. Linha 0 contém códigos CT, linha 1 códigos IN, ordenados com Arrays.sort e sem células nulas. A coluna indica a posição ordenada. Usar o prefixo para escolher a linha. A busca binária iterativa devolve índice ou -1. Reconstruir ao cadastrar ou carregar. Não confundir o índice com os valores da série.
- No JSON usar campo tipo com valores CONTABIL e INDICADOR, mapeados explicitamente aos dois subtipos. As competências são inteiros AAAAMM. Revalidar o estado na carga. Não persistir lambdas nem o índice.
- O fluxo comum usa polimorfismo. Reservar o switch com pattern matching do Java 21 para apresentar o destaque com conta ou indicador. Os dois filtros de exemplo selecionam variável ATIVO_TOTAL e duração de pelo menos quatro trimestres.

## 5. Rastreabilidade do Assessment

O quadro distingue o roteiro pedagógico da aplicação integrada. Os exercícios intermediários 2 a 6 e a demonstração da coleção com lambda do exercício 8 exigem evidências próprias. Para os testes de integração já executados, veja o README.

| Exercício | Implementação e evidência para o relatório |
|---|---|
| 1 | JDK 21, boas-vindas, java.version e os.name por System.getProperty. Compilar e executar no terminal. Registrar comandos reais e explicar bytecode e JVM. |
| 2 | Testar duas expressões de tipos primitivos distintos no JShell. O aluno escreve o cálculo de 5 a 10 linhas antes da revisão por IA. Registrar resultados, avaliação crítica, três perguntas socráticas sobre JDK e JVM, respostas e conclusão próprias. |
| 3 | Scanner recebe duração solicitada e quantidade de observações presentes. Sentinela -1 na duração. Validar duração positiva e presentes entre zero e duração antes de calcular cobertura. Classificar completa, parcial ou sem dados, repetir e contar válidas e inválidas. Reutilizar a classificação no serviço. |
| 4 | Linha titulo;descricao;variável;codigo. Validar estrutura, normalizar código sem regex, conferir tamanho e posições com Character e imprimir relatório com printf. Preservar campos vazios ao separar. Testar o lote abaixo. |
| 5 | String[] separarCampos(String), String normalizar(String), boolean validar(String) e boolean[] validar(String[]). Comparar com o mesmo lote. Explicar divisão de responsabilidades e sobrecarga. |
| 6 | Criar três consultas concretas de variáveis distintas. Demonstrar setter aceitando 3 e rejeitando -1 sem alterar 3. Guardar evidência antes da mudança do exercício 7. |
| 7 | Tornar Consulta abstrata. Implementar obterSerie nos dois subtipos com atributos exclusivos e super no construtor. Exibir dados e séries dos dois. |
| 8 | Executar a coleção de Validavel com os dois subtipos e a lambda. Explicar o uso do contrato comum. |
| 9 | No fluxo principal usar try, catch e finally. Contar e registrar tentativas de sucesso e falha. Tratar falha de escrita do histórico separadamente, sem ocultar o resultado da operação. |
| 10 | Montar índice com cinco CT e cinco IN. Buscar CT0001, IN0004 e CT9999. Demonstrar while, início, fim, meio e atualização dos limites. |
| 11 | Usar ArrayList, contagem por variável, Arrays.sort, Jackson, Catalogo.Resumo e filtro lambda. Salvar, reiniciar, recarregar e executar novamente ambos os subtipos. |
| 12 | Implementar filtrar(List<Consulta>, FiltroConsulta), demonstrar dois critérios, criar Destaque e apresentar com pattern matching. Justificar as escolhas. |
| 13 | Integrar as opções no main, sem repetir regras. Demonstrar sucesso, exceção e recuperação. Documentar dúvida de design, sugestão da IA, decisão e justificativa do aluno, além de duas decisões técnicas na conclusão. |

### Lote didático para os exercícios 4 e 5

| Linha | Resultado esperado |
|---|---|
| Ativo;Série trimestral;ATIVO_TOTAL; ct-0001 | CT0001 válido |
| ROE;Série histórica;ROE;IN0001 | IN0001 válido |
| Liquidez;Revisão;Liq;IN00A2 | Caractere inválido |
| Ativo;Teste;ATIVO_TOTAL;CT001 | Tamanho inválido |
| PL;Teste;PATRIMONIO_LIQUIDO;XX0002 | Prefixo inválido |
| PL;Teste;PATRIMONIO_LIQUIDO; | Quatro campos e código vazio inválido |
| ROE;Teste;IN0002 | Estrutura inválida |
| Linha vazia | Estrutura inválida |

O lote valida metadados. Uma execução exige complementar instituição, período e variável no menu.

## 6. Testes de aceitação e defesa

1. **Continuidade histórica.** Consultar Caixa, IdEntidade 00360305, ROE, 2021T2 e 2021T3. Na Gold local verificada na conversa, esperar códigos 00360305 e C0051626 e valores exibidos de 36,65% e 15,21%. Confirmar na base congelada. A variação deve ser calculada sobre valores brutos antes do arredondamento.
2. **Consulta contábil.** Solicitar ativo total da mesma instituição e comparar saldos com a extração Silver em cada competência. Conferir a unidade de origem.
3. **Lacuna controlada.** Usar uma cópia de teste claramente identificada. Para três trimestres com valores 0, ausente e -0,02, esperar dois presentes, cobertura parcial e lacuna no segundo trimestre.
4. **Falha recuperável.** Em base de teste sem valores para o intervalo, esperar exceção tratada e retorno ao menu. Após um sucesso e uma falha, verificar duas tentativas e um sucesso.
5. **Persistência.** Salvar os dois tipos, reiniciar e carregar. Conferir parâmetros, contadores, índice e execução. Testar também código duplicado e JSON inválido sem perder o catálogo em memória.
6. **Vídeo de até cinco minutos.** Mostrar estrutura e classes, executar consulta bem-sucedida, provocar falha tratada, recarregar JSON e explicar duas decisões. Webcam e tela compartilhada. Publicar como não listado e incluir o link na entrega.

Entrega prevista em nome_sobrenome_DR1_AT.zip com fontes Java, configuração de dependências, bases necessárias, JSON, histórico, relatório e link do vídeo. A matriz descreve o roteiro dos exercícios. Os exercícios individuais, o relatório autoral, o JShell e a defesa não são substituídos pela aplicação integrada.



