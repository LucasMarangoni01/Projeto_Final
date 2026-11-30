# Vínculo opcional de sensores de gás

## Fluxo de cadastro

Na página Sensores, o ADMIN pode cadastrar um sensor de gás sem flange
associada. Na página Flanges > Cadastrar ou Alterar, o campo **Sensor de gás
(opcional)** oferece sensores de gás cadastrados e livres, além dos próprios
vínculos da flange em edição. O inventário não possui um campo de nome
autônomo: o rótulo usa a descrição do tipo, fabricante, modelo e código de
identificação. A opção Nenhum sensor vinculado é o padrão no cadastro novo.
Um cadastro antigo com múltiplos sensores de gás oferece Manter vínculos
anteriores. Somente uma escolha explícita pode substituir esses vínculos.

A associação é administrativa, não significa instalação física. Ao mudar
o vínculo, o estado cadastral é reiniciado (exceto sensor desativado),
a data de instalação e a credencial anterior são removidas e o horário
do vínculo é registrado. Nenhuma leitura ou ocorrência antiga é excluída.
Sensores legados de outros tipos não são removidos pela seleção de gás.

## Persistência e validação

O relacionamento existente Sensor -> Flange continua sendo a fonte única
do vínculo. A coluna sensor_monitoramento.flange_id passa a aceitar NULL.
A chave estrangeira continua existente. O serviço transacional salva
a flange e os vínculos juntos, usa bloqueios de registros e rejeita
sensores associados a outra flange. A gestão de sensores valida o mesmo
princípio. O ADMIN continua sendo o perfil autorizado a gerir flanges e
sensores; usuários comuns consultam dados de sua unidade.

Na inicialização de um banco MySQL legado, a migração verifica se a
coluna ainda exige NOT NULL e, apenas nesse caso, altera sua nulabilidade.
Hibernate cria a nova coluna vinculado_em conforme a configuração de
atualização já existente. Faça backup antes de atualizar bancos reais
e valide permissões de alteração de esquema. A migração não deve ser
interpretada como teste de hardware.

## Monitoramento

As consultas de leituras atuais respeitam o sensor, a flange e o início
do vínculo. Leituras antigas continuam nos relatórios, associadas ao
ponto onde foram registradas. O Dashboard reutiliza os estados existentes:
SEM SENSOR VINCULADO, SENSOR NÃO INSTALADO, AGUARDANDO DADOS, SEM DADOS
RECENTES, falha registrada, alerta e normal cadastral. A ausência de
dados não é confirmação de desconexão ou vazamento. O intervalo visual
continua configurável; ocorrências reais existentes mantêm prioridade.

A integração MQTT de gás permanece desabilitada e não homologada. O
cadastro de sensores de gás não habilita credenciais nem detecção física.
A demonstração e as leituras de testes de software não comprovarão
vazamento de NaOH. Nenhum incidente de teste é gravado como real.

## Testes

JUnit e CI MySQL descartável: cadastro com e sem sensor, inventário
sem flange, vínculo posterior, substituição, desvinculação, conflito,
preservação de leitura histórica e estados de comunicação. A validação
da comunicação física e a conferência visual em navegador são separadas.
