package explorer;

import java.sql.*;
import java.util.*;
import explorer.Consulta.*;

public final class BaseDados implements AutoCloseable {
    private final Connection conexao;
    private final int minimo, maximo;
    // A base é um retrato imutável durante a sessão. Reutiliza a última série validada.
    private record Chave(Dados dados, Enum<?> variavel) {}
    private Chave ultima;
    private List<Ponto> serie;

    public BaseDados() throws SQLException {
        conexao = DriverManager.getConnection("jdbc:duckdb:");
        try (Statement st = conexao.createStatement()) {
            st.execute("CREATE VIEW gold AS FROM 'dados/gold/base_analitica_final.parquet'");
            st.execute("CREATE VIEW fato AS FROM 'dados/silver/fato_ifdata.parquet'");
            st.execute("CREATE VIEW contas AS FROM 'dados/silver/dim_conta_normalizada.parquet'");
            try (ResultSet r = st.executeQuery("SELECT min(AnoMes),max(AnoMes) FROM gold")) {
                r.next();
                minimo = r.getInt(1);
                maximo = r.getInt(2);
                if (minimo == 0) throw new SQLException("Gold vazia");
            }
        } catch (SQLException e) {
            conexao.close();
            throw e;
        }
    }

    public int contarInstituicoes(int periodo, String tipo) throws SQLException {
        Consulta.indice(periodo);
        if (periodo < minimo || periodo > maximo)
            throw new IllegalArgumentException("Período fora de " + janela());
        String sql = "SELECT count(DISTINCT IdEntidade) FROM gold WHERE AnoMes = ?";
        if (!tipo.isEmpty()) sql += " AND Tcb = ?";
        try (var st = conexao.prepareStatement(sql)) {
            st.setInt(1, periodo);
            if (!tipo.isEmpty()) st.setString(2, tipo);
            try (var resultado = st.executeQuery()) {
                resultado.next();
                return resultado.getInt(1);
            }
        }
    }

    public List<Instituicao> porTipo(int periodo, String tipo) throws SQLException {
        List<Instituicao> grupo = new ArrayList<>();
        String sql = "SELECT IdEntidade, NomeInstituicao FROM gold WHERE AnoMes = ? AND Tcb = ? ORDER BY NomeInstituicao, IdEntidade";
        try (var st = conexao.prepareStatement(sql)) {
            st.setInt(1, periodo);
            st.setString(2, tipo);
            try (var r = st.executeQuery()) {
                while (r.next()) grupo.add(new Instituicao(r.getString(1), r.getString(2)));
            }
        }
        return grupo;
    }

    public int primeiroPeriodo() { return minimo; }
    public int ultimoPeriodo() { return maximo; }
    public String janela() { return minimo + "–" + maximo; }

    public record Instituicao(String id, String nome) {}
    private final Map<String, String> nomes = new HashMap<>();

    public String nome(String id) { return nomes.getOrDefault(id, "Sem nome"); }

    public List<Instituicao> buscar(String termo, int inicio, int fim) throws SQLException {
        boolean ranking = termo.isBlank();
        String sql = ranking ? """
            SELECT g.IdEntidade, g.NomeInstituicao
            FROM gold g JOIN 'dados/gold/base_analitica.parquet' a USING(CodInst,AnoMes)
            WHERE g.AnoMes = ? AND g.Tcb IN ('B1','B2','B4') AND a.ATIVO_TOTAL IS NOT NULL
            ORDER BY a.ATIVO_TOTAL DESC, g.IdEntidade LIMIT 10
            """ : """
            SELECT IdEntidade, arg_max(NomeInstituicao, AnoMes) AS nome
            FROM gold WHERE AnoMes BETWEEN ? AND ?
            AND contains(strip_accents(lower(NomeInstituicao)), strip_accents(lower(?)))
            GROUP BY IdEntidade ORDER BY nome, IdEntidade
            """;
        List<Instituicao> bancos = new ArrayList<>();
        try (var st = conexao.prepareStatement(sql)) {
            st.setInt(1, ranking ? fim : inicio);
            if (!ranking) {
                st.setInt(2, fim);
                st.setString(3, termo.equalsIgnoreCase("BNDES") ? "nacional de desenvolvimento economico" : termo);
            }
            try (var r = st.executeQuery()) {
                while (r.next()) bancos.add(new Instituicao(r.getString(1), r.getString(2)));
            }
        }
        return bancos;
    }

    public void verificar(Dados d) throws SQLException {
        if (d.inicio() < minimo || d.fim() > maximo)
            throw new IllegalArgumentException("Período fora de " + janela());
        try (var st = conexao.prepareStatement("""
                SELECT NomeInstituicao FROM gold WHERE IdEntidade = ?
                AND NomeInstituicao IS NOT NULL ORDER BY AnoMes DESC LIMIT 1
                """)) {
            for (String id : d.instituicoes()) {
                if (nomes.containsKey(id)) continue;
                st.setString(1, id);
                try (var r = st.executeQuery()) {
                    if (!r.next()) throw new IllegalArgumentException("Instituição desconhecida no catálogo");
                    nomes.put(id, r.getString(1));
                }
            }
        }
    }

    public List<Ponto> indicadores(Dados d, ConsultaIndicador.Variavel indicador) throws SQLException {
        // Apenas nomes da enumeração podem selecionar colunas.
        return ler(new Chave(d, indicador), "SELECT AnoMes, CodInst, " + indicador.name()
                + " FROM gold WHERE IdEntidade = ? AND AnoMes BETWEEN ? AND ?");
    }

    public List<Ponto> saldos(Dados d, ConsultaContabil.Variavel conta) throws SQLException {
        // Calcular a defasagem antes do filtro de datas: junho e dezembro são acumulados.
        if (conta.resultado) {
            return ler(new Chave(d, conta), """
                WITH valores AS (
                    SELECT f.CodInst, f.AnoMes,
                        max(CASE WHEN n.ContaNormalizada <> 'ATIVO_TOTAL'
                            THEN CAST(f.Saldo AS DECIMAL(30,2)) END) AS fluxo,
                        max(CASE WHEN n.ContaNormalizada = 'ATIVO_TOTAL' THEN f.Saldo END) AS ativo,
                        count(*) > count(DISTINCT n.ContaNormalizada) AS duplicado
                    FROM fato f JOIN contas n USING (Conta, Relatorio)
                    WHERE n.ContaNormalizada IN (?, 'ATIVO_TOTAL')
                    GROUP BY f.CodInst, f.AnoMes
                ), serie AS (
                    SELECT g.AnoMes, g.CodInst, v.* EXCLUDE (AnoMes, CodInst),
                        lag(g.AnoMes) OVER w AS anterior, lag(g.CodInst) OVER w AS codigo_anterior,
                        lag(v.fluxo) OVER w AS fluxo_anterior, lag(v.ativo) OVER w AS ativo_anterior,
                        lag(v.duplicado) OVER w AS duplicado_anterior
                    FROM gold g LEFT JOIN valores v USING (CodInst, AnoMes)
                    WHERE g.IdEntidade = ?
                    WINDOW w AS (ORDER BY g.AnoMes)
                )
                SELECT AnoMes, CodInst, CASE
                    WHEN duplicado THEN error('Conta duplicada no trimestre')
                    WHEN AnoMes % 100 IN (3,9) THEN fluxo
                    WHEN anterior IS NULL OR anterior <> AnoMes - 3 THEN NULL
                    WHEN duplicado_anterior THEN error('Conta duplicada no trimestre anterior')
                    WHEN codigo_anterior <> CodInst AND (ativo IS NULL OR ativo_anterior IS NULL
                        OR abs(ativo / nullif(ativo_anterior,0) - 1) >= 0.20) THEN NULL
                    ELSE fluxo - fluxo_anterior END
                FROM serie WHERE AnoMes BETWEEN ? AND ?
                """);
        }
        return ler(new Chave(d, conta), """
            WITH saldo AS (
                SELECT f.CodInst, f.AnoMes, f.Saldo
                FROM fato f JOIN contas n USING (Conta, Relatorio)
                WHERE n.ContaNormalizada = ?
            )
            SELECT g.AnoMes, g.CodInst, s.Saldo
            FROM gold g LEFT JOIN saldo s USING (CodInst, AnoMes)
            WHERE g.IdEntidade = ? AND g.AnoMes BETWEEN ? AND ?
            """);
    }

    private List<Ponto> ler(Chave chave, String sql) throws SQLException {
        if (chave.equals(ultima)) return serie;
        Dados d = chave.dados();
        verificar(d);
        List<Ponto> lista = new ArrayList<>();
        for (String id : d.instituicoes()) {
            lista.addAll(lerInstituicao(chave, sql, id));
        }
        serie = List.copyOf(lista);
        ultima = chave;
        return serie;
    }

    private List<Ponto> lerInstituicao(Chave chave, String sql, String id) throws SQLException {
        Dados d = chave.dados();
        Map<Integer,Ponto> observacoes = new HashMap<>();
        try (var st = conexao.prepareStatement(sql)) {
            int i = 1;
            if (chave.variavel() instanceof ConsultaContabil.Variavel)
                st.setString(i++, chave.variavel().name());
            st.setString(i++, id);
            st.setInt(i++, d.inicio());
            st.setInt(i, d.fim());
            try (var r = st.executeQuery()) {
                while (r.next()) {
                    int mes = r.getInt(1);
                    var ponto = new Ponto(id, nome(id), mes, r.getString(2), r.getBigDecimal(3));
                    if (observacoes.putIfAbsent(mes, ponto) != null)
                        throw new SQLException("Mais de um valor encontrado para " + mes);
                }
            }
        }
        List<Ponto> lista = new ArrayList<>();
        for (int i = Consulta.indice(d.inicio()); i <= Consulta.indice(d.fim()); i++) {
            int mes = i / 4 * 100 + (i % 4 + 1) * 3;
            lista.add(observacoes.getOrDefault(mes, new Ponto(id, nome(id), mes, null, null)));
        }
        return lista;
    }

    @Override public void close() throws SQLException { conexao.close(); }
}
