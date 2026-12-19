# Origem e controle de versão dos dados

Fonte do recorte — arquivos locais do [ETL_RentabilidadeBancaria](https://github.com/Lid-js/ETL_RentabilidadeBancaria), derivados do IF.Data e de séries macroeconômicas. Pasta de origem relativa ao ETL: dados/ifdata_output. Cópia integral dos oito Parquet disponíveis em 17/12/2026. A data da cópia não identifica a data de publicação do Banco Central.

| Camada | Arquivo Parquet | Uso nesta versão |
|---|---|---|
| Silver | fato_ifdata | 13.223.859 registros de saldos |
| Silver | dim_conta_normalizada | Mapeamento por Conta e Relatorio |
| Silver | dim_conta | Catálogo original preservado |
| Silver | dim_instituicao | Cadastro preservado |
| Silver | dim_instituicao_individual | Cadastro individual preservado |
| Silver | dim_periodo | Calendário preservado |
| Gold | base_analitica | Base intermediária preservada |
| Gold | base_analitica_final | 172.921 observações de 3.140 identificadores entre 200003 e 202606 |

O número de identificadores considera todos os tipos de instituição presentes na Gold. A aplicação não aplica automaticamente o recorte de bancos da tese. O menu consulta três dos oito arquivos, sem alterar nenhum Parquet. Para saldos, o universo pesquisável fica limitado à correspondência histórica disponível na Gold final.

## Integridade e atualização

Os hashes SHA-256 em dados/SHA256.txt foram conferidos com as origens. Para verificar as cópias, execute na raiz do projeto em PowerShell.

```powershell
Get-Content dados/SHA256.txt | ForEach-Object {
    $hash, $arquivo = $_ -split '  ', 2
    if ((Get-FileHash -LiteralPath $arquivo -Algorithm SHA256).Hash -ne $hash) { throw $arquivo }
}
```

A cópia é independente do ETL. Para atualizar, feche a aplicação, preserve a versão anterior, copie o conjunto coerente de Parquet após o ETL terminar, gere novamente o manifesto e altere dados/versao.txt. O identificador usado nesta cópia combina a competência final e os 12 primeiros caracteres do hash do manifesto. A aplicação lê esse rótulo, sem recalcular os hashes na inicialização. Reabra o programa e confira o período e o teste de continuidade. Evite misturar arquivos de execuções diferentes.

