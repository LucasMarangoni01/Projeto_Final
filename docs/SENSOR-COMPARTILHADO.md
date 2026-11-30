# Sensor compartilhado — inventário FlangeGuard

Um dispositivo do inventário (perfil genérico ou gás) pode ser associado cadastralmente a várias flanges. A FK original é mantida por compatibilidade com registros anteriores; a tabela sensor_flange_adicional registra as associações extras, com chaves estrangeiras e unicidade do par sensor/flange. Não há clonagem de sensores ou alteração dos identificadores.

O Hibernate cria a tabela adicional na atualização do esquema existente. Nenhum registro anterior é apagado. A remoção de uma associação não altera as outras. Quando a flange primária é removida, uma associação remanescente assume a FK original. Somente a retirada do último vínculo reinicia o status cadastral. A exclusão do sensor exige que todos os vínculos sejam retirados.

O seletor apresenta sensores ativos gerenciáveis, inclusive os já utilizados, e mantém a assinatura de vínculos da flange para controle concorrente. A página de flanges e o dashboard consultam os vínculos primário e adicionais. O total do dashboard conta dispositivos únicos dentro do escopo autorizado, não associações. A instalação é um estado cadastral do dispositivo, não uma confirmação de cobertura física por flange.

A integração térmica legada continua com associação exclusiva e não é modificada. As associações de inventário não são canais de telemetria; não atribuem leituras ou alarmes de uma flange a outra nem certificam cobertura de vazamento. MQ-2 permanece demonstrativo, sem integração física habilitada. Não houve alteração de application.properties.

Validação: testes de persistência MySQL descartável verificam o vínculo simultâneo, seleção compartilhada, ausência de duplicidade, recarga das associações, retirada da flange primária sem perder a secundária, preservação de instalação e bloqueio da exclusão enquanto vinculada. A atualização do banco local e a conferência em navegador permanecem fora da CI.
