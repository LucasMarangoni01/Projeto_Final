# Cadastro e comunicação do protótipo

- Associar um sensor gerenciável ativa o cadastro automaticamente. Não existe confirmação manual. A última desvinculação retorna ao inventário livre; outras associações preservam a instalação.
- O Hibernate atualiza o esquema e a migração ativa vínculos antigos que estavam apenas cadastrados. Não são criadas amostras fictícias.
- O estado de comunicação é derivado exclusivamente de amostras autenticadas recentes. Para amostras de bancada, o prazo de inatividade é 60 segundos. A interface consulta o estado periodicamente.
- A recepção usa o consumidor MQTT existente, quando habilitado. O código cadastrado identifica o dispositivo; cada mensagem de bancada contém token, idMensagem único, valorBruto inteiro e coletadaEmEpochMs (horário UTC em milissegundos de uma origem sincronizada). Mensagens retidas, antigas, duplicadas, com credencial inválida ou campos de alarme misturados não atualizam o estado.
- A credencial individual é configurada separadamente pelo administrador; não altera a instalação cadastral. A leitura bruta e seu horário são persistidos no MySQL, separadamente das leituras térmicas. Todas as flanges associadas consultam o estado do mesmo dispositivo.
- Não há firmware Arduino no repositório. Um Uno sem interface de rede requer uma ponte de comunicação; a configuração e o teste físico do dispositivo não estão comprovados pelo teste do servidor.
- O fluxo é educacional/de bancada. MQ-2/MQ-135 não comprovam detecção de NaOH. Amostras brutas não são ppm, confirmação de vazamento, indicação de normalidade ou comando de atuadores. Não substituem instrumentação industrial apropriada.
