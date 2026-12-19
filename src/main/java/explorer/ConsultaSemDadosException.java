package explorer;

// Exceção de negócio do Exercício 9: a consulta não tem dados no período pedido.
public class ConsultaSemDadosException extends Exception {

    public ConsultaSemDadosException(Consulta c) {
        super(mensagem(c));
    }

    // Exemplo: Sem dados de retorno sobre o patrimônio líquido anualizado
    // para "Banco do Brasil mar2000" no período de 03/2000 a 03/2000.
    private static String mensagem(Consulta c) {
        String variavel = c.nomeVariavel().replace(" (%)", "").replace(" (vezes)", "");
        variavel = Character.toLowerCase(variavel.charAt(0)) + variavel.substring(1);
        var dados = c.getDados();
        return "Sem dados de " + variavel + " para \"" + dados.titulo() + "\" no período de "
                + mesAno(dados.inicio()) + " a " + mesAno(dados.fim()) + ".";
    }

    // 200003 -> 03/2000
    private static String mesAno(int periodo) {
        return String.format("%02d/%d", periodo % 100, periodo / 100);
    }
}
