package explorer;

import java.util.*;
import java.io.*;
import java.nio.file.*;
import java.sql.SQLException;
import explorer.Consulta.*;

public final class BankDataExplorer {
    private final Scanner teclado;
    private final BaseDados base;
    private final String versao;
    private final ServicoConsulta servico = new ServicoConsulta();
    private final Path arquivo = Path.of("dados/consultas.json");
    private Catalogo catalogo = new Catalogo();
    private boolean alterado;
    private boolean gravacaoBloqueada;
    private int tentativas;

    private BankDataExplorer(Scanner teclado, BaseDados base) throws IOException {
        this.teclado = teclado;
        this.base = base;
        versao = Files.readString(Path.of("dados/versao.txt")).strip();
    }
    public static void main(String[] args) {
        System.out.printf("%nBem-vindo ao BankData Explorer%nJava %s  |  %s%n",
                System.getProperty("java.version"), System.getProperty("os.name"));
        try (var scanner = new Scanner(System.in); var base = new BaseDados()) {
            new BankDataExplorer(scanner, base).menu();
        } catch (SQLException | IOException e) {
            System.err.println("Falha ao abrir a base. Execute na raiz do projeto. " + e.getMessage());
            System.exit(1);
        }
    }

    private String ler(String pergunta) {
        System.out.print(pergunta + " > ");
        return teclado.nextLine().strip();
    }

    // Segura a tela até o usuário ler o resultado.
    private void pausar() {
        ler("\nPressione Enter para voltar ao menu");
    }

    // Repete a pergunta até receber um texto não vazio.
    private String lerObrigatorio(String pergunta) {
        while (true) {
            String texto = ler(pergunta);
            if (!texto.isBlank()) return texto;
            System.out.println("Este campo é obrigatório.");
        }
    }

    // Repete a pergunta até receber um número dentro da faixa.
    private int lerInteiro(String pergunta, int minimo, int maximo) {
        while (true) {
            String texto = ler(pergunta);
            try {
                int n = Integer.parseInt(texto);
                if (n >= minimo && n <= maximo) return n;
            } catch (NumberFormatException e) {
                // Texto e números fora da faixa recebem a mesma orientação.
            }
            System.out.printf("Digite um número de %d a %d.%n", minimo, maximo);
        }
    }

    // Repete a pergunta até receber um trimestre válido entre menor e o último da base.
    private int lerPeriodo(String pergunta, int menor) {
        while (true) {
            String texto = ler(pergunta + " AAAAMM (" + base.janela() + ")");
            try {
                int periodo = Integer.parseInt(texto);
                Consulta.indice(periodo);
                if (periodo >= menor && periodo <= base.ultimoPeriodo()) return periodo;
                System.out.println("Use um trimestre entre " + menor + " e " + base.ultimoPeriodo() + ".");
            } catch (NumberFormatException e) {
                System.out.println("Digite só números, por exemplo 202106.");
            } catch (IllegalArgumentException e) {
                System.out.println(e.getMessage() + ".");
            }
        }
    }

    // Nome legível de uma variável, como "Lucro líquido" em vez de LUCRO_LIQUIDO.
    private String nomeAmigavel(String variavel) {
        for (var conta : ConsultaContabil.Variavel.values())
            if (conta.name().equals(variavel)) return conta.nome;
        for (var indicador : ConsultaIndicador.Variavel.values())
            if (indicador.name().equals(variavel)) return indicador.nome;
        return variavel.replace('_', ' ');
    }

    private String submenu(String titulo, String opcoes) {
        System.out.println("\n  " + titulo);
        System.out.println(opcoes);
        System.out.println("  0  Voltar");
        return ler("Escolha uma opção");
    }
    private Categoria escolherCategoria() {
        Categoria[] categorias = Categoria.values();
        System.out.println("\n  FILTRAR POR VARIÁVEL");
        for (int i = 0; i < categorias.length; i++)
            System.out.printf("  %2d  %s%n", i + 1, nomeAmigavel(categorias[i].name()));
        System.out.println("   0  Voltar");
        int n = lerInteiro("Variável", 0, categorias.length);
        return n == 0 ? null : categorias[n - 1];
    }

    private List<String> escolherVariaveis(boolean contabil) {
        List<String> opcoes = new ArrayList<>();
        if (contabil) {
            System.out.println("\nCONTAS CONTÁBEIS | R$ bilhões");
            for (var conta : ConsultaContabil.Variavel.values()) {
                opcoes.add(conta.name());
                String tipo = conta.resultado ? "trimestre" : "saldo";
                System.out.printf("  %2d  %-10s %s%n", opcoes.size(), tipo, conta.nome);
            }
        } else {
            System.out.println("\nINDICADORES FINANCEIROS");
            for (var indicador : ConsultaIndicador.Variavel.values()) {
                opcoes.add(indicador.name());
                System.out.printf("  %2d  %-12s %s%n", opcoes.size(), indicador, indicador.nome);
            }
        }
        System.out.println("Cada item gera uma consulta para os mesmos bancos e período.");
        while (true) {
            String entrada = ler("Números separados por vírgula ou 0 para cancelar");
            if (entrada.equals("0")) return List.of();
            List<String> itens = new ArrayList<>();
            try {
                for (String parte : entrada.split(",", -1)) {
                    int n = Integer.parseInt(parte.strip());
                    if (n < 1 || n > opcoes.size()) throw new NumberFormatException();
                    String item = opcoes.get(n - 1);
                    if (!itens.contains(item)) itens.add(item);
                }
                return itens;
            } catch (NumberFormatException erro) {
                System.out.println("Use números da lista. Exemplo: 1,3");
            }
        }
    }

    private String nomesResumidos(Dados dados) {
        List<String> nomes = new ArrayList<>();
        for (String id : dados.instituicoes()) {
            if (nomes.size() == 5) break;
            nomes.add(base.nome(id));
        }
        int restantes = dados.instituicoes().size() - nomes.size();
        if (restantes > 0) nomes.add("mais " + restantes);
        return String.join(", ", nomes);
    }

    private void mostrarConsulta(Consulta c) {
        System.out.println(c);
        System.out.println("  " + nomesResumidos(c.getDados()));
    }

    private String semAcentos(String texto) {
        return java.text.Normalizer.normalize(texto, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    private static final int POR_PAGINA = 30;

    private List<String> colunaBanco(BaseDados.Instituicao banco, int numero, boolean marcado) {
        List<String> linhas = new ArrayList<>();
        String prefixo = String.format("%3d [%s] ", numero, marcado ? "X" : " ");
        String nome = banco.nome();
        // Quebra nomes extensos sem esconder a parte que distingue os bancos.
        while (nome.length() > 36) {
            int corte = nome.lastIndexOf(' ', 36);
            if (corte <= 0) corte = 36;
            linhas.add(prefixo + nome.substring(0, corte));
            nome = nome.substring(corte).stripLeading();
            prefixo = "        ";
        }
        linhas.add(prefixo + nome);
        return linhas;
    }

    private void mostrarPagina(List<BaseDados.Instituicao> bancos, Set<String> marcados,
                               int primeiro, int limite) {
        if (primeiro == limite) {
            System.out.println("Nenhuma instituição encontrada.");
            return;
        }
        int meio = primeiro + (limite - primeiro + 1) / 2;
        String linha = "-".repeat(91);
        System.out.println(linha);
        for (int i = primeiro; i < meio; i++) {
            var banco = bancos.get(i);
            var esquerda = colunaBanco(banco, i + 1, marcados.contains(banco.id()));
            int j = meio + (i - primeiro);
            List<String> direita = List.of();
            if (j < limite) {
                var outro = bancos.get(j);
                direita = colunaBanco(outro, j + 1, marcados.contains(outro.id()));
            }
            for (int k = 0; k < Math.max(esquerda.size(), direita.size()); k++) {
                String a = k < esquerda.size() ? esquerda.get(k) : "";
                String b = k < direita.size() ? direita.get(k) : "";
                System.out.printf("%-44s | %s%n", a, b);
            }
        }
        System.out.println(linha);
    }

    private List<String> selecionar(int inicio, int fim, List<BaseDados.Instituicao> grupo) throws SQLException {
        Map<String, BaseDados.Instituicao> selecionados = new LinkedHashMap<>();
        boolean porTipo = !grupo.isEmpty();
        String termo = "";
        int pagina = 0;
        while (true) {
            List<BaseDados.Instituicao> bancos = new ArrayList<>();
            if (termo.equals("*")) {
                System.out.println("Instituições marcadas");
                bancos.addAll(selecionados.values());
            } else if (porTipo) {
                for (var banco : grupo) {
                    if (semAcentos(banco.nome()).contains(semAcentos(termo))) bancos.add(banco);
                }
            } else {
                System.out.println(termo.isEmpty() ? "Maiores bancos por ativo em " + fim + " (até 10)"
                        : "Resultados para " + termo);
                bancos = base.buscar(termo, inicio, fim);
            }
            int paginas = Math.max(1, (bancos.size() + POR_PAGINA - 1) / POR_PAGINA);
            pagina = Math.min(pagina, paginas - 1);
            int primeiro = pagina * POR_PAGINA;
            int limite = Math.min(primeiro + POR_PAGINA, bancos.size());
            mostrarPagina(bancos, selecionados.keySet(), primeiro, limite);
            if (paginas > 1) System.out.printf("Página %d/%d | > próxima | < anterior%n", pagina + 1, paginas);
            System.out.println();
            System.out.println();
            boolean revisao = !selecionados.isEmpty();
            if (revisao) {
                System.out.println("REVISÃO DA SELEÇÃO | Instituições marcadas: " + selecionados.size());
                System.out.println("Para alterar, digite os números ou busque outro nome. Use * para ver as marcadas.");
            } else {
                System.out.println("SELEÇÃO DE INSTITUIÇÕES");
                System.out.println("Digite os números (ex.: 1,3) ou busque pelo nome.");
            }
            if (porTipo) System.out.println("T marcar todo o grupo (" + grupo.size() + ") | L limpar seleção");
            System.out.println("+ lista inicial | 0 cancelar");
            System.out.println();
            String entrada = ler(revisao ? "Confirma a seleção? [Enter ou S para confirmar]" : "Quais instituições deseja marcar?");
            if (revisao && entrada.equalsIgnoreCase("s")) return List.copyOf(selecionados.keySet());
            if (revisao && entrada.equalsIgnoreCase("n")) continue;
            if (entrada.equals("0")) return List.of();
            if (entrada.equals(">")) { pagina++; continue; }
            if (entrada.equals("<")) { pagina = Math.max(0, pagina - 1); continue; }
            if (porTipo && entrada.equalsIgnoreCase("T")) {
                selecionados.clear();
                for (var banco : grupo) selecionados.put(banco.id(), banco);
                termo = "";
                pagina = 0;
                continue;
            }
            if (porTipo && entrada.equalsIgnoreCase("L")) {
                selecionados.clear();
                continue;
            }
            if (entrada.isEmpty()) {
                if (!selecionados.isEmpty()) return List.copyOf(selecionados.keySet());
                System.out.println("Marque ao menos uma instituição.");
            } else if (entrada.matches("[0-9,; ]+")) {
                try {
                    Set<Integer> numeros = new LinkedHashSet<>();
                    for (String valor : entrada.split("[,; ]+", -1)) {
                        int n = Integer.parseInt(valor);
                        if (n <= primeiro || n > limite) throw new NumberFormatException();
                        numeros.add(n);
                    }
                    for (int n : numeros) {
                        var banco = bancos.get(n - 1);
                        if (selecionados.remove(banco.id()) == null) selecionados.put(banco.id(), banco);
                    }
                } catch (NumberFormatException e) {
                    System.out.println("Use somente números exibidos na lista. Seleção mantida.");
                }
            } else {
                termo = entrada.equals("+") ? "" : entrada;
                pagina = 0;
            }
        }
    }

    private void cadastrar(boolean contabil) throws SQLException {
        String codigo = catalogo.proximo(contabil ? "CT" : "IN");
        // O usuário escolhe período, bancos e variáveis primeiro e dá o nome da consulta no final.
        int inicio = lerPeriodo("Início", base.primeiroPeriodo());
        int fim = lerPeriodo("Fim", inicio);
        String modo;
        while (true) {
            modo = ler("Instituições: 1 Nome ou maiores (Enter) | 2 Grupo por TCB | 0 Cancelar");
            if (modo.isEmpty() || modo.equals("1") || modo.equals("2") || modo.equals("0")) break;
            System.out.println("Escolha 1, 2 ou 0.");
        }
        if (modo.equals("0")) return;
        List<String> bancos = modo.equals("2") ? selecionarTipo(fim) : selecionar(inicio, fim, List.of());
        if (bancos.isEmpty()) return;
        // O título ainda não existe; um texto provisório permite verificar a base antes das variáveis.
        base.verificar(new Dados(codigo, "provisório", "provisório", bancos, inicio, fim));
        List<String> itens = escolherVariaveis(contabil);
        if (itens.isEmpty()) return;

        String sugestao = bancos.size() + (bancos.size() == 1 ? " instituição" : " instituições")
                + ", " + inicio + " a " + fim;
        if (itens.size() == 1) sugestao = nomeAmigavel(itens.get(0)) + " - " + sugestao;
        String titulo = ler("\nNome da consulta (Enter para usar \"" + sugestao + "\")");
        if (titulo.isBlank()) titulo = sugestao;
        String descricao = ler("Descrição (opcional)");
        if (descricao.isBlank()) descricao = titulo;
        int primeiro = Integer.parseInt(codigo.substring(2));
        if (primeiro + itens.size() - 1 > 9999) throw new IllegalStateException("Códigos insuficientes");
        List<Consulta> novas = new ArrayList<>();
        for (String item : itens) {
            String id = codigo.substring(0, 2) + String.format(Locale.ROOT, "%04d", primeiro + novas.size());
            String nome = itens.size() == 1 ? titulo : titulo + " - " + nomeAmigavel(item);
            Dados parametros = new Dados(id, nome, descricao, bancos, inicio, fim);
            if (contabil) {
                novas.add(new ConsultaContabil(parametros, ConsultaContabil.Variavel.valueOf(item), 0));
            } else {
                novas.add(new ConsultaIndicador(parametros, ConsultaIndicador.Variavel.valueOf(item), 0));
            }
        }
        for (Consulta nova : novas) mostrarConsulta(nova);
        if (ler("Gravar no catálogo? [s/N]").equalsIgnoreCase("s")) {
            for (Consulta nova : novas) catalogo.adicionar(nova);
            System.out.println("Consultas cadastradas: " + novas.size());
            salvarCatalogo();
        }
    }
    private Consulta selecionarConsulta() {
        var consultas = catalogo.listar();
        if (consultas.isEmpty()) {
            System.out.println("Nenhuma consulta carregada. Cadastre pela opção 1 ou 2, ou carregue o catálogo em 6 → 2.");
            return null;
        }
        System.out.println("\n  EXECUTAR CONSULTA");
        for (int i = 0; i < consultas.size(); i++) {
            Consulta consulta = consultas.get(i);
            System.out.printf("  %2d  %s%n", i + 1, consulta.getDados().titulo());
        }
        System.out.println("   0  Voltar");
        while (true) {
            String escolha = ler("Número da consulta");
            if (escolha.equals("0")) return null;
            try {
                int numero = Integer.parseInt(escolha);
                if (numero >= 1 && numero <= consultas.size()) return consultas.get(numero - 1);
            } catch (NumberFormatException ignorada) {
                // A mesma orientação vale para texto e números fora da lista.
            }
            System.out.println("Escolha um número da lista ou 0 para voltar.");
        }
    }

    private void executar() {
        Consulta c = selecionarConsulta();
        if (c == null) return;
        ServicoConsulta.Resultado resultado = null;
        String status = "interrompida";
        try {
            resultado = servico.executar(c, base);
            status = resultado.cobertura();
            resultado.mostrar();
            salvarCatalogo();
        } catch (ConsultaSemDadosException | SQLException e) {
            status = e.getMessage();
            System.out.println(status);
        } finally {
            System.out.println("Tentativas nesta sessão: " + ++tentativas);
            try { servico.registrar(Path.of("dados/historico.txt"), c.getCodigo(), versao, status); }
            catch (IOException e) { System.out.println("Falha no histórico: " + e.getMessage()); }
        }
        if (resultado != null) perguntarExportacao(resultado);
        else pausar();
    }

    // A exportação é oferecida logo após uma execução com sucesso.
    private void perguntarExportacao(ServicoConsulta.Resultado resultado) {
        if (!ler("Exportar o resultado para CSV? [s/N]").equalsIgnoreCase("s")) return;
        Path destino = Path.of("dados", nomeArquivo(resultado.consulta()));
        try {
            resultado.exportar(destino);
            System.out.println("Exportado para " + destino);
        } catch (IOException e) {
            System.out.println("Falha ao exportar: " + e.getMessage());
        }
        pausar();
    }

    // Exemplo: "CT0002 - Lucro do BNDES - 17-12-2026 22h24m05s.csv".
    // Mantém só letras, números, espaços e hífens, que o Windows aceita em nomes de arquivo.
    private String nomeArquivo(Consulta consulta) {
        StringBuilder titulo = new StringBuilder();
        for (char c : consulta.getDados().titulo().toCharArray()) {
            if (Character.isLetterOrDigit(c) || c == ' ' || c == '-') titulo.append(c);
        }
        String limpo = titulo.toString().strip();
        if (limpo.length() > 60) limpo = limpo.substring(0, 60).strip();
        String quando = java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("dd-MM-yyyy HH'h'mm'm'ss's'"));
        return consulta.getCodigo() + " - " + limpo + " - " + quando + ".csv";
    }

    private void listar(List<Consulta> lista) {
        if (lista.isEmpty()) System.out.println("Nenhuma consulta encontrada.");
        lista.forEach(this::mostrarConsulta);
    }
    private void destaque() {
        System.out.println("\n  CONSULTA MAIS UTILIZADA");
        var selecionada = catalogo.destaque();
        if (selecionada.isEmpty()) {
            System.out.println("  Ainda não há consultas executadas com sucesso.");
            return;
        }
        Catalogo.Destaque destaque = selecionada.get();
        Consulta consulta = destaque.consulta();
        var dados = consulta.getDados();
        String tipo = switch (consulta) {
            // o pattern matching testa o subtipo e já entrega a variável convertida
            case ConsultaContabil c -> "Consulta contábil · conta " + c.getConta().name()
                    + " · " + c.unidade();
            case ConsultaIndicador i -> "Consulta de indicador · " + i.getIndicador().name()
                    + " · em " + i.unidade();
            default -> "Consulta";
        };
        System.out.println("  Título         " + dados.titulo());
        System.out.println("  Tipo           " + tipo);
        System.out.println("  Variável       " + consulta.nomeVariavel());
        System.out.println("  Instituições   " + dados.instituicoes().size());
        System.out.printf("  Período        %d a %d%n", dados.inicio(), dados.fim());
        System.out.println("  Critério       " + destaque.motivo());
    }

    // Mostra as últimas 5 linhas do histórico, lidas do arquivo.
    private void mostrarHistorico() {
        List<String> linhas;
        try {
            linhas = servico.lerHistorico(Path.of("dados/historico.txt"));
        } catch (IOException e) {
            System.out.println("Falha ao ler o histórico: " + e.getMessage());
            return;
        }
        if (linhas.isEmpty()) {
            System.out.println("\nNenhuma execução registrada ainda.");
            return;
        }
        int inicio = Math.max(0, linhas.size() - 5);
        System.out.printf("%n  ÚLTIMAS EXECUÇÕES (%d de %d no arquivo)%n", linhas.size() - inicio, linhas.size());
        System.out.println("  Data e hora        Código  Situação");
        for (String linha : linhas.subList(inicio, linhas.size())) {
            String[] partes = linha.split(" \\| ", 4); // data | código | versão | situação
            if (partes.length < 4) {
                System.out.println("  " + linha);
                continue;
            }
            String data = partes[0].length() >= 16
                    ? partes[0].substring(8, 10) + "/" + partes[0].substring(5, 7) + "/"
                      + partes[0].substring(0, 4) + " " + partes[0].substring(11, 16)
                    : partes[0];
            String situacao = partes[3].length() > 60 ? partes[3].substring(0, 57) + "..." : partes[3];
            System.out.printf("  %-18s %-7s %s%n", data, partes[1], situacao);
        }
    }

    private void salvarCatalogo() {
        alterado = true;
        if (gravacaoBloqueada) {
            System.out.println("Arquivo protegido após erro de leitura. Alterações apenas em memória.");
            return;
        }
        try {
            catalogo.salvar(arquivo, versao);
            alterado = false;
            System.out.println("Catálogo salvo.");
        } catch (IOException e) {
            System.out.println("Falha ao salvar o catálogo: " + e.getMessage());
        }
    }

    private void carregarCatalogo() {
        try {
            catalogo = Catalogo.carregar(arquivo, base, versao);
            alterado = false;
            gravacaoBloqueada = false;
            System.out.println("Consultas carregadas: " + catalogo.resumo().total());
        } catch (IOException | SQLException | RuntimeException e) {
            gravacaoBloqueada = !Files.notExists(arquivo);
            System.out.println("Falha ao ler o catálogo: " + e.getMessage());
        }
    }

    private boolean descartar() {
        return !alterado || ler("Descartar alterações não salvas? [s/N]").equalsIgnoreCase("s");
    }
    private void mostrarMenu() {
        System.out.println("""

                ============================================================
                  BANKDATA EXPLORER
                  Consulta de saldos contábeis e indicadores financeiros
                  de instituições brasileiras por trimestre
                ------------------------------------------------------------
                  MENU PRINCIPAL
                ============================================================
                  1  Gravar consulta contábil
                  2  Gravar consulta de indicador
                  3  Listar, localizar ou excluir
                  4  Executar consulta
                  5  Analisar catálogo
                  6  Salvar ou carregar catálogo
                  7  Estimar intervalo do ROE
                ------------------------------------------------------------
                   0  Sair
                ============================================================""");
        if (gravacaoBloqueada) System.out.println("  Gravação bloqueada. Verifique dados/consultas.json e recarregue com 6 → 2.");
        else if (alterado) System.out.println("  Há alterações não salvas. Use 6 → 1 para tentar novamente.");
    }

    private void mostrarResumo() {
        var resumo = catalogo.resumo();
        System.out.println("\n  RESUMO DO CATÁLOGO");
        System.out.printf("  Total: %d   |   Contábeis: %d   |   Indicadores: %d%n",
                resumo.total(), resumo.contabeis(), resumo.indicadores());
        if (resumo.total() == 0) {
            System.out.println("  Nenhuma consulta no catálogo atual.");
            return;
        }

        System.out.println("\n  CONSULTAS CADASTRADAS");
        String formato = "  %-6s | %-15s | %5s | %-20s | %s%n";
        String linha = "-".repeat(84);
        System.out.println(linha);
        System.out.printf(formato, "Código", "Período", "Inst.", "Variável", "Título");
        System.out.println(linha);
        for (Consulta consulta : catalogo.listar()) {
            var dados = consulta.getDados();
            String periodo = dados.inicio() + " a " + dados.fim();
            String variavel = consulta.variavel().replace('_', ' ');
            System.out.printf(formato, consulta.getCodigo(), periodo, dados.instituicoes().size(),
                    variavel, dados.titulo());
        }
        System.out.println(linha);
    }

    private void gerenciarConsultas() {
        var consultas = catalogo.listar();
        if (consultas.isEmpty()) {
            System.out.println("Nenhuma consulta cadastrada.");
            pausar();
            return;
        }
        System.out.println("\n  CONSULTAS CADASTRADAS\n");
        for (int i = 0; i < consultas.size(); i++) {
            Consulta consulta = consultas.get(i);
            System.out.printf("  %2d  %-6s  %s%n", i + 1, consulta.getCodigo(), consulta.getDados().titulo());
        }
        System.out.println();
        // Aceita o número da lista ou o código. Os dois caminhos usam a busca binária do catálogo.
        Consulta escolhida = null;
        while (escolhida == null) {
            String entrada = ler("Número ou código da consulta (Enter para voltar)");
            if (entrada.isEmpty()) return;
            String codigo = entrada;
            try {
                int numero = Integer.parseInt(entrada);
                if (numero < 1 || numero > consultas.size()) {
                    System.out.println("Escolha um número da lista.");
                    continue;
                }
                codigo = consultas.get(numero - 1).getCodigo();
            } catch (NumberFormatException e) {
                // Não é número: tratar como código, por exemplo CT0001.
            }
            try {
                escolhida = catalogo.localizar(codigo);
            } catch (IllegalArgumentException e) {
                System.out.println(e.getMessage() + ". Exemplo: CT0001");
            }
        }
        mostrarConsulta(escolhida);
        if (!ler("Excluir esta consulta? [s/N]").equalsIgnoreCase("s")) return;
        catalogo.excluir(escolhida);
        System.out.println("Consulta removida do catálogo.");
        salvarCatalogo();
    }

    private String significado(String tipo) {
        return switch (tipo) {
            case "B1" -> "Banco comercial, múltiplo com carteira comercial ou caixa econômica";
            case "B2" -> "Banco múltiplo sem carteira comercial, de câmbio ou de investimento";
            case "B4" -> "Banco de desenvolvimento";
            case "B3S" -> "Cooperativa de crédito singular";
            case "B3C" -> "Central ou confederação de cooperativas de crédito";
            case "N1" -> "Não bancário de crédito";
            case "N2" -> "Não bancário do mercado de capitais";
            case "N4" -> "Instituição de pagamento";
            default -> "Tipo não classificado";
        };
    }

    private List<String> selecionarTipo(int periodo) throws SQLException {
        int total = base.contarInstituicoes(periodo, "");
        if (total == 0) {
            System.out.println("Sem dados para este trimestre.");
            return List.of();
        }
        String[] tipos = {"B1", "B2", "B4", "B3S", "B3C", "N1", "N2", "N4"};
        Locale brasil = Locale.forLanguageTag("pt-BR");
        String linha = "-".repeat(80);
        String formato = " %-4s  %-66s %,6d%n";
        System.out.println("\n" + "=".repeat(80));
        System.out.printf(" %-61s %16s%n", "TIPO DE CONSOLIDADO BANCÁRIO",
                "Ref. %02d/%04d".formatted(periodo % 100, periodo / 100));
        System.out.println(linha);
        System.out.printf(" %-4s  %-66s %6s%n", "TCB", "Descrição", "Qtd.");
        int classificados = 0;
        int subtotal = 0;
        for (String tipo : tipos) {
            if (tipo.equals("B1") || tipo.equals("B3S") || tipo.equals("N1")) {
                System.out.println(linha);
                subtotal = 0;
            }
            int quantidade = base.contarInstituicoes(periodo, tipo);
            System.out.printf(brasil, formato, tipo, significado(tipo), quantidade);
            classificados += quantidade;
            subtotal += quantidade;
            if (tipo.equals("B4")) System.out.printf(brasil, formato, "", "Subtotal de bancos", subtotal);
            if (tipo.equals("B3C")) System.out.printf(brasil, formato, "", "Subtotal de cooperativas", subtotal);
            if (tipo.equals("N4")) System.out.printf(brasil, formato, "", "Subtotal de instituições não bancárias", subtotal);
        }
        if (total > classificados)
            System.out.printf(brasil, formato, "", "Outros ou sem classificação", total - classificados);
        System.out.println(linha);
        System.out.printf(brasil, formato, "", "TOTAL DE INSTITUIÇÕES", total);
        System.out.println("=".repeat(80));
        while (true) {
            String codigo = ler("Tipo no trimestre final (ex.: B4) ou 0 para voltar").toUpperCase(Locale.ROOT);
            if (codigo.equals("0")) return List.of();
            for (String tipo : tipos) {
                if (tipo.equals(codigo)) {
                    var grupo = base.porTipo(periodo, tipo);
                    if (grupo.isEmpty()) break;
                    System.out.println(tipo + " - " + significado(tipo) + " | " + grupo.size() + " instituições");
                    return selecionar(periodo, periodo, grupo);
                }
            }
            System.out.println("Escolha um tipo com instituições disponíveis.");
        }
    }

    private String escolherAcao() {
        return switch (ler("Escolha uma opção")) {
            case "1" -> "contabil";
            case "2" -> "indicador";
            case "3" -> "gerenciar";
            case "4" -> "executar";
            case "5" -> switch (submenu("ANALISAR CATÁLOGO", "  1  Filtrar consultas\n  2  Resumo e destaque\n  3  Histórico de execuções")) {
                case "1" -> "filtrar";
                case "2" -> "resumo";
                case "3" -> "historico";
                case "0" -> "voltar";
                default -> "";
            };
            case "6" -> switch (submenu("CATÁLOGO", "  1  Salvar catálogo\n  2  Carregar catálogo")) {
                case "1" -> "salvar";
                case "2" -> "carregar";
                case "0" -> "voltar";
                default -> "";
            };


            case "7" -> "intervalo";
            case "0" -> "sair";
            default -> "";
        };
    }

    private void menu() {
        System.out.println("Período " + base.janela());
        if (!Files.notExists(arquivo)) carregarCatalogo();
        while (true) {
            mostrarMenu();
            try {
                switch (escolherAcao()) {
                    case "voltar" -> { }
                    case "contabil" -> cadastrar(true);
                    case "indicador" -> cadastrar(false);
                    case "gerenciar" -> gerenciarConsultas();
                    case "executar" -> executar();
                    case "filtrar" -> {
                        String filtro = submenu("FILTRAR CONSULTAS", "  1  Por variável\n  2  Por duração mínima");
                        if (filtro.equals("1")) {
                            var categoria = escolherCategoria();
                            if (categoria != null) {
                                long quantidade = catalogo.contar(categoria);
                                String nome = nomeAmigavel(categoria.name());
                                if (quantidade == 0) {
                                    System.out.println("\nNenhuma consulta de " + nome + " no catálogo.");
                                } else {
                                    System.out.printf("%n%d %s de %s no catálogo:%n", quantidade,
                                            quantidade == 1 ? "consulta" : "consultas", nome);
                                    listar(Catalogo.filtrar(catalogo.listar(), c -> c.categoria() == categoria));
                                }
                                pausar();
                            }
                        } else if (filtro.equals("2")) {
                            int maximo = Consulta.indice(base.ultimoPeriodo()) - Consulta.indice(base.primeiroPeriodo()) + 1;
                            int n = lerInteiro("Duração mínima em trimestres", 1, maximo);
                            listar(Catalogo.filtrar(catalogo.listar(), c -> c.getDados().duracao() >= n));
                            pausar();
                        } else if (!filtro.equals("0")) System.out.println("Opção inválida");
                    }
                    case "resumo" -> {
                        mostrarResumo();
                        if (catalogo.resumo().total() > 0) destaque();
                        pausar();
                    }
                    case "historico" -> {
                        mostrarHistorico();
                        pausar();
                    }
                    case "salvar" -> salvarCatalogo();
                    case "carregar" -> {
                        if (descartar()) carregarCatalogo();
                    }


                    case "intervalo" -> {
                        IntervaloRoe.analisar(teclado);   // Exercício 3
                        pausar();
                    }
                    case "sair" -> { if (descartar()) return; }
                    default -> System.out.println("Opção inválida");
                }
            } catch (NoSuchElementException e) { return; }
            catch (IllegalArgumentException | IllegalStateException | SQLException e) {
                System.out.println("Operação recusada: " + e.getMessage());
            }
        }
    }
}
