package explorer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.nio.file.Path;

// Execute esta classe separadamente. O catálogo de trabalho não é alterado.
public class DemonstracaoAT {
    public static void main(String[] args) throws Exception {
        testarCodigos();
        Catalogo catalogo = new Catalogo();
        List<String> caixa = List.of("00360305");
        for (int i = 5; i >= 1; i--) {
            Consulta.Dados saldo = new Consulta.Dados("CT000" + i, "Ativo " + i,
                "Caixa", caixa, 202103, 202100 + Math.min(i, 4) * 3);
            Consulta.Dados indicador = new Consulta.Dados("IN000" + i, "Indicador " + i,
                "Caixa", caixa, 202106, 202109);
            catalogo.adicionar(new ConsultaContabil(saldo, ConsultaContabil.Variavel.ATIVO_TOTAL, 0));
            ConsultaIndicador.Variavel tipo = ConsultaIndicador.Variavel.ROE;
            if (i == 5) tipo = ConsultaIndicador.Variavel.Liq;
            catalogo.adicionar(new ConsultaIndicador(indicador, tipo, 0));
        }
        System.out.println(catalogo.resumo());
        Consulta a = catalogo.localizar("CT0001");
        Consulta b = catalogo.localizar("IN0004");
        System.out.println(a);
        System.out.println(b);
        System.out.println(catalogo.localizar("IN0005"));
        try {
            catalogo.localizar("CT9999");
            throw new AssertionError("Código inexistente encontrado");
        } catch (IllegalArgumentException erro) {
            System.out.println("CT9999: " + erro.getMessage());
        }
        System.out.println("Alterar para 3: " + a.setSucessos(3));
        System.out.println("Alterar para -1: " + a.setSucessos(-1));
        System.out.println("Valor preservado: " + a.getSucessos());

        List<Consulta> todas = catalogo.listar();
        FiltroConsulta roe = c -> c.categoria() == Consulta.Categoria.ROE;
        FiltroConsulta anual = c -> c.getDados().duracao() >= 4;
        System.out.println("Filtro ROE: " + Catalogo.filtrar(todas, roe));
        System.out.println("Filtro de duração: " + Catalogo.filtrar(todas, anual));

        try (BaseDados base = new BaseDados()) {
            List<Validavel> validacoes = new ArrayList<>();
            validacoes.add(a);
            validacoes.add(b);
            validacoes.add(fonte -> fonte.ultimoPeriodo() > 0);
            for (Validavel item : validacoes) {
                System.out.println("Validação: " + item.podeExecutar(base));
            }
            System.out.println("Ativo: " + a.obterSerie(base));
            System.out.println("ROE: " + b.obterSerie(base));
            Path arquivo = Path.of("dados", "demonstracao-at.json");
            catalogo.salvar(arquivo, "demonstracao");
            Catalogo recuperado = Catalogo.carregar(arquivo, base, "demonstracao");
            System.out.println("Após carregar: " + recuperado.resumo());
            System.out.println(recuperado.localizar("IN0004").obterSerie(base));
            System.out.println(recuperado.destaque());
        }
    }

    private static void testarCodigos() {
        String[] linhas = {
            "Ativo;Caixa;ATIVO_TOTAL; ct-0001 ",
            "Rentabilidade;Caixa;ROE;IN0001",
            "Liquidez;Caixa;Liq;IN00A2",
            "Ativo;Teste;ATIVO_TOTAL;CT001",
            "PL;Teste;PATRIMONIO_LIQUIDO;XX0002",
            "PL;Teste;PATRIMONIO_LIQUIDO;",
            "ROE;Teste;IN0002",
            ""
        };
        String[] codigos = new String[linhas.length];
        for (int i = 0; i < linhas.length; i++) {
            try {
                String[] campos = Codigos.separarCampos(linhas[i]);
                codigos[i] = Codigos.normalizar(campos[3]);
                System.out.printf("%d %-45s %-7s %s%n", i + 1, Arrays.toString(campos),
                    codigos[i], Codigos.validar(codigos[i]) ? "válido" : "inválido");
            } catch (IllegalArgumentException erro) {
                System.out.println((i + 1) + " " + erro.getMessage());
            }
        }
        boolean[] lote = Codigos.validar(codigos);
        for (int i = 0; i < lote.length; i++) {
            if (lote[i] != Codigos.validar(codigos[i])) throw new AssertionError("Divergência no lote");
        }
        System.out.println("Validação em lote: " + Arrays.toString(lote));
    }
}
