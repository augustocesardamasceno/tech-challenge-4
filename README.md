# Plataforma de Feedback Serverless (Java 17)

Aplicação para o Tech Challenge Fase 4: duas funções serverless em Azure Functions (HTTP e Timer), persistência em Azure Table Storage e alertas/relatórios via Azure Communication Services Email.

## Arquitetura
- **SubmitFeedback (HTTP POST /api/avaliacao)**: recebe `{descricao, nota 0-10}`, valida, grava em Table Storage e envia e-mail imediato quando nota <= 3 (crítico).
- **WeeklyReport (Timer)**: executa semanalmente (cron `0 0 12 * * 1`), agrega últimos `REPORT_DAYS` (padrão 7), calcula média, contagem por dia e por urgência, envia e-mail com o relatório.
- **Serviços de apoio**: Azure Storage (Table), Azure Communication Services Email, Application Insights (monitoramento criado automaticamente pelo plano Consumption).

## Pré-requisitos locais
- Java 17 e Maven.
- Azure Functions Core Tools v4+.
- Opcional: Azurite para simular `AzureWebJobsStorage` localmente ou uma Storage Account real.

## Configuração local
1) Copie `local.settings.json` e preencha:
```
AzureWebJobsStorage=<string de conexão da Storage> (UseDevelopmentStorage=true com Azurite)
COMMUNICATION_SERVICES_CONNECTION_STRING=endpoint=...;accesskey=...
ADMIN_EMAIL=<e-mail remetente e destino configurado no ACS>
REPORT_DAYS=7
```
2) Inicie Azurite (se usar local): `azurite --table --blob --queue`.
3) Rode a função localmente:
```
mvn clean package
mvn azure-functions:run
```
4) Teste o endpoint:
```
curl -i -X POST http://localhost:7071/api/avaliacao \
  -H "Content-Type: application/json" \
  -d '{"descricao":"Boa aula","nota":8}'
```
Para gerar alerta crítico: usar nota <= 3.
5) Dispare o relatório manualmente para gravação do vídeo (sem esperar o cron):
```
curl -X POST http://localhost:7071/admin/functions/WeeklyReport \
  -H "Content-Type: application/json" \
  -d "{}"
```

## Passo a passo de provisionamento no Azure
> Requer Azure CLI logada (`az login`) e subscription selecionada.

```
RG=<region-group-name>
STORAGE=<backstor-name>
FUNCAPP=<function-name>
LOCATION=southbrazil

az group create -n $RG -l $LOCATION
az storage account create -n $STORAGE -g $RG -l $LOCATION --sku Standard_LRS --kind StorageV2
STORAGE_CONNECTION=$(az storage account show-connection-string -n $STORAGE -g $RG --query connectionString -o tsv)

# Communication Services (Email)
ACS=<asc>
az communication create --name $ACS --resource-group $RG --data-location unitedstates --location global
ACS_CONNECTION=$(az communication connection-string show --name $ACS --resource-group $RG --query connectionString --out tsv)

# Function App (Consumption, Java 17)
PLAN=$FUNCAPP-plan
az functionapp plan create -g $RG -n $PLAN --sku Y1 --is-linux --location $LOCATION
az functionapp create -g $RG -p $PLAN -n $FUNCAPP --runtime java --runtime-version 17 --functions-version 4 --storage-account $STORAGE

# Configurações de app
az functionapp config appsettings set -g $RG -n $FUNCAPP --settings AzureWebJobsStorage=\"$STORAGE_CONNECTION\" COMMUNICATION_SERVICES_CONNECTION_STRING=\"$ACS_CONNECTION\" ADMIN_EMAIL=<seu-email-verificado-no-ACS> REPORT_DAYS=7
```

### Deploy pelo Maven
Com o CLI configurado (usa `pom.xml`):
```
mvn -DskipTests clean package

cd target/azure-functions/<function-name>
zip -r ../<function-name>.zip *
cd ../../..

az functionapp deployment source config-zip \
  -g <region-group-name> \
  -n <function-name> \
  --src target/azure-functions/<function-name>.zip \
  --timeout 1200
```

## Monitoramento e alertas
- Application Insights é criado automaticamente pelo Function App em plano Consumption; 
- Table Storage guarda todos os feedbacks na tabela `feedbacks`.
- Alertas críticos chegam via e-mail configurado em `ADMIN_EMAIL`.

## Testes (dev)
- **Envio de feedback**: executar `mvn azure-functions:run`, enviar POST para `http://localhost:7071/api/avaliacao` com nota alta e depois nota 0-3 para mostrar alerta.
- **Persistência**: mostrar tabela `feedbacks` pelo Azure Portal (Storage Explorer embutido).
- **Relatório semanal**: acionar manualmente `WeeklyReport` com o `curl` do passo 5 e mostrar e-mail recebido com média e contagens.
- **Deploy**: rodar `mvn azure-functions:deploy` e repetir o POST no endpoint em produção `https://<FUNCAPP>.azurewebsites.net/api/avaliacao`.

## Variáveis necessárias (dev)
- `AzureWebJobsStorage`: string de conexão da Storage.
- `COMMUNICATION_SERVICES_CONNECTION_STRING`: string do Azure Communication Services.
- `SENDER_EMAIL`: remetente do domínio gerenciado do ACS (ex.: `DoNotReply@<dominio>.azurecomm.net`).
- `ADMIN_EMAIL`: e-mail que vai receber alerta/relatório.
- `REPORT_DAYS`: opcional, padrão 7.
