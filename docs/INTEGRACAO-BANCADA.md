# Cadastro e comunicação do protótipo

- Associar um sensor gerenciável ativa o cadastro automaticamente. Não existe confirmação manual. A última desvinculação retorna ao inventário livre; outras associações preservam a instalação.
- O Hibernate atualiza o esquema e a migração ativa vínculos antigos que estavam apenas cadastrados. Não são criadas amostras fictícias.
- O estado de comunicação é derivado exclusivamente de amostras autenticadas recentes. Para amostras de bancada, o prazo de inatividade é 60 segundos. A interface consulta o estado periodicamente.
- A recepção usa o consumidor MQTT existente, quando habilitado. O código cadastrado identifica o dispositivo; cada mensagem de bancada contém token, idMensagem único, valorBruto inteiro e coletadaEmEpochMs (horário UTC em milissegundos de uma origem sincronizada). Mensagens retidas, antigas, duplicadas, com credencial inválida ou campos de alarme misturados não atualizam o estado.
- A credencial individual é configurada separadamente pelo administrador; não altera a instalação cadastral. A leitura bruta e seu horário são persistidos no MySQL, separadamente das leituras térmicas. Todas as flanges associadas consultam o estado do mesmo dispositivo.
- Não há firmware Arduino no repositório. Um Uno sem interface de rede pode utilizar a ponte USB serial `scripts/arduino_bridge.py`, incluída no projeto. Ela lê somente linhas numéricas completas realmente recebidas da porta serial e publica com o código e credencial cadastrados. Não envia mensagens quando não há leitura, não utiliza valores fictícios e não controla atuadores. A configuração e o teste físico do dispositivo não estão comprovados pelo teste do servidor.
- O fluxo é educacional/de bancada. MQ-2/MQ-135 não comprovam detecção de NaOH. Amostras brutas não são ppm, confirmação de vazamento, indicação de normalidade ou comando de atuadores. Não substituem instrumentação industrial apropriada.

## Ponte USB serial (bancada educacional)

A ponte tem dependências em `scripts/requirements-arduino.txt` e aceita parâmetros de porta, velocidade serial, código do sensor e broker. Consulte `python scripts/arduino_bridge.py --help`. O firmware deve emitir uma linha numérica por amostra, e o computador deve ter o relógio sincronizado. A credencial é fornecida no ambiente `FG_SENSOR_TOKEN`, nunca incluída no código ou no repositório. O consumidor MQTT do Spring Boot precisa estar habilitado e o broker disponível. Conexões remotas da ponte exigem TLS. Esta opção não constitui uma integração validada para detecção industrial.

## Telemetria FlangeGuard — HTTP local sem Mosquitto (Arduino Uno)

No computador de bancada, habilite em `src/main/resources/application.properties`:

```properties
app.mqtt.enabled=false
app.telemetria.http.enabled=true
```

A rota HTTP está habilitada no ambiente local padrão e desabilitada nos perfis prod e vercel. Não utilize esta configuração local em um servidor público. Substitua a antiga propriedade `app.bancada.http.enabled` por `app.telemetria.http.enabled`, caso tenha configurado a versão anterior. Não exponha a rota por proxy ou na internet.
O POST exato de bancada usa a credencial individual do hardware, sem alterar a autenticação
e o CSRF do restante do site. A validação e o armazenamento de amostras são os mesmos do MQTT.
Não gera incidentes, não controla atuadores e não confirma a presença de gás ou NaOH.

1. Inicie o Spring Boot e mantenha o Arduino conectado por USB.
2. No sistema, associe o sensor a uma flange ativa e gere uma credencial em Configurar comunicação.
3. No Arduino IDE, confirme a COM e o baud (9600); o firmware deve usar `Serial.println(leitura);`.
   Feche o Monitor Serial antes de iniciar a ponte.
4. Na raiz do projeto, caso a execução de scripts seja permitida, use Windows PowerShell:

```powershell
.\scripts\arduino_http_bridge.ps1 -Porta COM3 -Sensor SENSOR-0001
```

Alternativa, se Python e pyserial já estiverem disponíveis:

```powershell
python scripts/arduino_http_bridge.py --porta COM3 --sensor SENSOR-0001
```

Troque COM3 pela porta real. A porta HTTP padrão é 80; use -HttpPort ou --http-port se diferente.
A ponte solicita o token sem exibi-lo se FG_SENSOR_TOKEN não estiver configurado.
Não inclua credenciais no firmware, Git ou mensagens. Se scripts estiverem bloqueados por política
institucional, solicite autorização ao instrutor/TI; não contorne as restrições.

HTTP 204 confirma persistência da amostra; 400 indica dados ou credencial rejeitados; 403 indica
origem não local; 404 indica rota indisponível; 409 indica mensagem repetida. Verifique o sensor
na interface. Ausência de comunicação deve ser refletida após o prazo de 60 segundos.
O valor bruto do Arduino Uno está na faixa 0–1023 e não é uma concentração em ppm.

## Painel de telemetria física

- Consultas autenticadas a cada 3 s; escopo de unidade e associações múltiplas, sem duplicar sensor.
- Histórico de até 120 amostras e 20 eventos do sensor selecionado na sessão vigente de credencial. Dados persistidos em MySQL.
- Eventos de comunicação registrados uma vez por transição; verificação de perda a cada 5 s, prazo de 60 s.
- Faixas ADC opcionais em Sensores, configuradas por ADMIN; histerese demonstrativa de 20 contagens. Eventos separados dos incidentes industriais e da simulação. Som curto opcional na página, não é sirene de emergência.
- Mapa usa última contagem ADC e disponibilidade; não identifica a origem física de uma alteração.
- Para validar no SENAI: iniciar Spring Boot, rodar a ponte COM3, verificar painel e histórico, interromper e aguardar prazo de comunicação, reconectar, conferir persistência ao reiniciar. Testes de faixas devem usar demonstração eletrônica autorizada; não gerar fumaça ou liberar produtos químicos.

A ponte PowerShell tenta reabrir a mesma COM a cada 3 s quando indisponível; Ctrl+C encerra manualmente. Se o Windows atribuir outra porta, reinicie a ponte com a COM correta. Não contorne permissões da instituição.

## Operação somente com dados registrados

A simulação visual e os testes de emergência administrativos foram removidos da interface e suas rotas de escrita foram bloqueadas. O histórico antigo de exercícios permanece isolado no banco para auditoria, sem consulta pela central operacional. As faixas ADC continuam classificações acadêmicas de leituras físicas, não emergências industriais. Os testes automatizados continuam disponíveis para validar o código.

## Estados ADC na interface
As faixas configuradas por sensor alimentam os estados ADC_NORMAL, ADC_ATENCAO e ADC_CRITICO do mapa e os alertas de leitura. Sem limites, o estado é não avaliado. Não há valor de limite criado automaticamente. O painel consulta a cada três segundos; os avisos sonoros de leitura dependem de ativação no navegador e o silenciamento vale apenas para eventos ativos. Uma nova transição recebe outra chave. A ausência de comunicação é cinza e não encerra automaticamente uma condição ambiental. O CSV de alertas recentes utiliza a mesma consulta autenticada e mostra áreas atualmente associadas. O buzzer do Arduino é independente do navegador: conferir a correspondência entre limites do firmware e limites configurados no cadastro, com o instrutor; valores ADC não são ppm nem critérios industriais.

## Configuração de faixas ADC
Sensores de telemetria bruta recebem os valores experimentais iniciais 350/650 (normal 0–349, atenção 350–649, crítico 650–1023). Os limites existentes válidos são preservados. O ambiente HTTP local inicializa sensores antigos sem faixas válidas ao iniciar; novos sensores elegíveis são inicializados na criação. Os limites são fronteiras compartilhadas de intervalos inteiros contínuos de 0 a 1023; o início da atenção é pelo menos 20 e o crítico deve estar pelo menos 21 contagens acima, preservando a histerese existente. Na página Sensores, um ADMIN pode editar os limites ou restaurar os padrões por POST com CSRF. Alterar a configuração reclassifica a última amostra recente sem criar leitura ou modificar seu horário; uma transição por configuração é identificada no histórico. Se não houver dados recentes, aguarda-se uma nova amostra. O gráfico mostra os limites atuais, não uma reconstrução histórica. Os parâmetros são exclusivamente experimentais e não indicam concentração, vazamento de NaOH ou condição segura. A configuração é do back-end; não modifica automaticamente o firmware nem o buzzer físico.

## Avisos ADC globais
O menu compartilhado inclui uma faixa persistente de aviso e um diálogo automático para novas condições críticas não reconhecidas. Usa exclusivamente alertas ativos da consulta autorizada por unidade; no Dashboard e Alertas reaproveita a resposta da telemetria, nas demais páginas consulta o resumo a cada 3 s. Reconhecer grava horário e conta no evento de telemetria, sem alterar leitura, comunicação ou condição ativa. Silenciamento e avisos já apresentados são mantidos na sessão da aba, por conta e chave de evento; uma nova chave pode tocar novamente. A preferência de áudio é reaproveitada na navegação, mas a permissão pode exigir nova interação. O navegador exige interação para ativar áudio; a interface indica bloqueio/desativação. Não há diagnóstico de vazamento: o título é anormalidade ambiental crítica, e localização corresponde às áreas vinculadas atualmente. Falhas da consulta mantêm o último estado visível marcado como desatualizado, com som pausado. O protótipo não substitui instrumentos industriais ou procedimentos de segurança.

## Experiência crítica global
A consulta global a cada 3 s usa exclusivamente os alertas ativos autenticados. A faixa integra a navegação superior, e uma moldura de emergência não interativa indica condições ADC críticas. O diálogo exige ciência explícita quando há evento persistido ainda não reconhecido; Escape não fecha nessa condição. Os atalhos deliberados para mapa e detalhes continuam disponíveis e o aviso pendente reaparece na navegação. O reconhecimento encerra o diálogo inicial quando todos os eventos críticos estão reconhecidos, não encerra o alerta. O contador contabiliza sensores/eventos ativos, não flanges duplicadas. Limite atual, valor na identificação, leitura atual e duração calculada no servidor são exibidos separadamente. A leitura não comprova vazamento de soda cáustica. Sem comunicação, consulta indisponível ou evento sem registro reconhecível são tratados separadamente, sem impedir acesso às funções essenciais. Som ADC é habilitável após interação do navegador; preferência por aba, mute por evento, prioridade para alarmes operacionais existentes. O áudio de fundo não é garantido. Movimento reduzido respeitado.

## Cinco níveis experimentais e confirmação
Padrões 350, 500, 650 e 850 ADC. Limites antigos atenção/crítico preservados, novas fronteiras derivadas quando há espaço; se não houver, a faixa adicional fica indisponível até ajuste. Administrador pode configurar quatro inícios. Histerese de 20 ADC. Atenção visual, advertência aviso curto, crítico e emergência recorrentes. Confirmação explícita em segundo diálogo; reconhecimento não encerra estado. Eventos novos agrupam mudanças de faixa por código de ocorrência e armazenam início, flanges cadastradas na identificação e duração quando a faixa retorna ao normal. Falha de comunicação não encerra por normalização. Registro do último silenciamento por evento, usuário e horário; som é local à aba. Dados anteriores não são reconstruídos retroativamente. Sem inferência de presença de NaOH ou substituição de equipamento certificado.

A reclassificação para normal por configuração não encerra a ocorrência: registra a alteração de faixa, mas conserva o código até uma nova amostra física na faixa normal. O encerramento do agrupamento ADC é automático por retorno real à faixa normal; não representa resolução industrial verificada.

## Conexão USB pelo Dashboard (sem PowerShell)
No computador local autorizado, inicie o Spring Boot pelo IntelliJ após importar as dependências Maven (jSerialComm 2.11.4). Conecte o Uno por USB, feche o Monitor Serial e qualquer ponte externa. Entre como ADMIN pelo localhost, use Conexão Arduino > Detectar dispositivos, selecione a COM e o sensor instalado e clique Conectar Arduino. O firmware deve transmitir linhas completas de 0 a 1023 a 9600 baud (Serial.println). A primeira leitura completa após sincronização e persistência habilita Recebendo dados. A aplicação tem uma sessão USB por processo; a própria porta é exclusiva no sistema operacional. A opção de início automático salva porta, sensor e conta autorizadora no MySQL local. Desconectar libera a porta e desativa o início automático. Se a COM mudar, desconecte, detecte e selecione outra. Após 60 s sem leitura válida a conexão tenta reabrir a mesma porta, sem fabricar amostras. O pipeline Java reutiliza a persistência e classificação da telemetria, valida cadastro, autorização ADMIN e geração da credencial; não recebe valores ADC pelo navegador. Credenciais HTTP existentes não são alteradas. A rota HTTP continua disponível para uso alternativo, não execute as duas pontes simultaneamente. Desabilitado em prod/vercel. Não publicar a API local por proxy ou internet. TI deve autorizar driver/biblioteca nativa e acesso USB. Teste físico obrigatório antes da apresentação. Não é equipamento de segurança industrial.

A autorização serial guarda internamente a versão da credencial (hash já armazenado), não o token em claro. O valor nunca sai nos DTOs de conexão. Rotação da credencial, desativação do usuário ou sensor invalidam a sessão quando chega outra amostra. O início automático é uma preferência do banco local, não deve ser compartilhado entre máquinas com portas diferentes.

## Conexões Arduino — múltiplos dispositivos
Os controles ficam em Conexões Arduino no menu ADMIN local. Detecte portas e selecione um sensor instalado por Arduino. O Dashboard mostra o resumo de conexões USB e preserva os gráficos e leituras individuais no seletor existente. Cada sensor tem sua própria sessão de leitura, parser, reconexão, configuração e última amostra; até 16 sessões por processo. Uma porta ou sensor reservado (inclusive em reconexão) não pode ser usado em outra sessão. O registro anterior de configuração única é reaproveitado pelo ID existente; novas preferências são registradas separadamente. A desconexão manual libera apenas a porta escolhida e desabilita seu início automático. A comunicação da telemetria geral continua sujeita ao prazo de 60 s sem amostras, enquanto a página USB indica a interrupção assim que a biblioteca a detecta. Se a COM mudar, desconecte e selecione a nova porta. Não utilize a ponte HTTP simultaneamente para o mesmo sensor. A origem física é associada manualmente: o protocolo numérico não autentica a identidade do Arduino.

## Reconhecimento após estabilização
Eventos críticos e de emergência não reconhecidos permanecem disponíveis para ciência, mesmo após uma mudança de faixa ou perda de comunicação. O resumo global retorna esses registros com situação PENDENTE_RECONHECIMENTO, separados dos alertas ATIVO. O diálogo não fecha por normalização da amostra; o usuário confirma o reconhecimento persistido. O som, o contador de críticos ativos e a moldura de emergência acompanham somente condições atuais. A consulta respeita os vínculos e autorização vigentes, inclusive eventos anteriores ainda sem reconhecimento; não cria novos dados. Atalhos deliberados de segurança continuam disponíveis.
