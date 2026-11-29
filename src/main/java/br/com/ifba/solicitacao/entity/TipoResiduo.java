package br.com.ifba.solicitacao.entity;

/**
 * Tipos de resíduo aceitos na coleta, cada um com a quantidade máxima de unidades
 * permitida por solicitação. O entulho também tem limite de volume (1 m³), validado no service.
 */
public enum TipoResiduo {
    MOVEIS("Móveis", 5),
    ELETRODOMESTICOS("Eletrodomésticos", 3),
    ELETRONICOS("Eletrônicos", 10),
    RECICLAVEIS("Recicláveis", 20),
    ENTULHO_REFORMA("Entulho de reforma limitado a 1 m³", 10),
    PNEUS("Pneus", 4),
    ROUPAS("Roupas", 20);

    private final String descricao;
    private final int quantidadeMaxima;

    TipoResiduo(String descricao, int quantidadeMaxima) {
        this.descricao = descricao;
        this.quantidadeMaxima = quantidadeMaxima;
    }

    public String getDescricao() {
        return descricao;
    }

    public int getQuantidadeMaxima() {
        return quantidadeMaxima;
    }
}
