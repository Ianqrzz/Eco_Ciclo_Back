package br.com.ifba.solicitacao.dto.request;

public enum TipoDataFiltro {
    DATA_SOLICITACAO("dataSolicitacao"),
    DATA_AGENDADA("dataAgendada"),
    DATA_CONCLUSAO("dataConclusao");

    private final String campoEntidade;

    TipoDataFiltro(String campoEntidade) {
        this.campoEntidade = campoEntidade;
    }

    public String getCampoEntidade() {
        return campoEntidade;
    }

    public static TipoDataFiltro ouPadrao(TipoDataFiltro tipoData) {
        return tipoData != null ? tipoData : DATA_SOLICITACAO;
    }
}
