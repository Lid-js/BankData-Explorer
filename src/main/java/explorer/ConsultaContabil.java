package explorer;

import com.fasterxml.jackson.annotation.*;
import java.sql.SQLException;
import java.util.*;

public final class ConsultaContabil extends Consulta {
    public enum Variavel {
        ATIVO_TOTAL("Ativo total", false),
        PATRIMONIO_LIQUIDO("Patrimônio líquido", false),
        LUCRO_LIQUIDO("Lucro líquido", true),
        DISPONIBILIDADES("Disponibilidades", false),
        APLICACOES_INTERFINANCEIRAS("Aplicações interfinanceiras de liquidez", false),
        CARTEIRA_CREDITO("Carteira de crédito", false),
        OPERACOES_CREDITO("Operações de crédito", false),
        DEPOSITOS_TOTAIS("Depósitos totais", false),
        PECLD("Perdas estimadas com créditos de liquidação duvidosa", false),
        RESULTADO_INTERMEDIACAO("Resultado de intermediação financeira", true),
        RENDAS_PRESTACAO_SERVICOS("Rendas de prestação de serviços", true),
        RENDAS_TARIFAS("Rendas de tarifas bancárias", true),
        DESPESAS_PESSOAL("Despesas de pessoal", true),
        DESPESAS_ADMINISTRATIVAS("Despesas administrativas", true),
        RESULTADO_ANTES_TRIBUTACAO("Resultado antes da tributação", true),
        IR_CSLL("Imposto de renda e contribuição social sobre o lucro", true);
        public final String nome;
        public final boolean resultado;
        Variavel(String nome, boolean resultado) {
            this.nome = nome;
            this.resultado = resultado;
        }
    }

    private final Variavel conta;

    @JsonCreator
    public ConsultaContabil(@JsonProperty("dados") Dados dados,
            @JsonProperty("conta") Variavel conta, @JsonProperty("sucessos") int sucessos) {
        super(dados, Categoria.valueOf(Objects.requireNonNull(conta).name()), sucessos);
        if (!getCodigo().startsWith("CT")) throw new IllegalArgumentException("Prefixo incompatível");
        this.conta = Objects.requireNonNull(conta);
    }

    public Variavel getConta() { return conta; }
    @Override public String variavel() { return conta.name(); }
    @Override public String nomeVariavel() { return conta.nome; }
    @Override public String unidade() { return conta.resultado ? "R$ por trimestre" : "saldo original"; }
    @Override public List<Ponto> obterSerie(BaseDados base) throws SQLException {
        return base.saldos(getDados(), conta);
    }
    @Override public boolean podeExecutar(BaseDados base) throws SQLException {
        return obterSerie(base).stream().anyMatch(p -> p.codInst() != null && p.valor() != null);
    }
}
