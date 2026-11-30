# Central de sensores

O inventário usa a entidade Sensor e o relacionamento opcional existente com Flange.
Nome, modelo e tipo descritivo são textos livres; fabricante e descrição são opcionais.
O identificador é gerado no back-end no padrão SENSOR-0001, SENSOR-0002 etc. Uma tabela de sequência com AUTO_INCREMENT reserva números de forma concorrente; códigos antigos e arquivados são respeitados, podendo haver lacunas. A coluna possui restrição única e não é editável.
A exclusão exige confirmação e ausência de vínculo; é lógica, para preservar a
rastreabilidade das leituras, incidentes e relatórios. O perfil ADMIN permanece
responsável pelo gerenciamento. A página oferece busca e filtro de disponibilidade. O formulário não permite mudar vínculo, instalação, identificador ou perfil técnico: vínculos são gerenciados exclusivamente nas flanges. A edição preserva os dados técnicos legados.

## Integração
Novos registros usam perfil interno INVENTARIO_GENERICO, sem credenciais ou
protocolo de hardware. O tipo livre não seleciona uma lógica de detecção.
Sensores de gás e novos sensores de inventário disponíveis aparecem na
seleção opcional das flanges. Vínculos legados de instrumentação ficam
preservados. O Dashboard atualiza estado e identificação dos sensores
vinculados na consulta de sete segundos. Leituras e incidentes históricos
continuam associados ao sensor original e à flange registrada.
O inventário consulta o diagnóstico de comunicação com o mesmo classificador
utilizado pelo painel. Cadastro e vínculo não significam comunicação ativa.

## Migração
Hibernate acrescenta nome_sensor, tipo_descritivo, arquivado_em e a tabela sequencia_sensor. O perfil
interno anterior e identificadores permanecem preservados; dados antigos
sem nome ou descrição usam a identificação e o tipo legado como apresentação.
A migração verifica a coluna de perfil técnico do MySQL para incluir o novo
valor quando necessário. Faça backup e valide em uma cópia do banco existente
antes de atualizar uma instalação. Não execute testes sobre a base real.

## Limites
A integração física depende de validação independente por responsável técnico.
O contrato legado não recebe novas modalidades por meio de texto livre.
Não há validação de detecção de NaOH líquido nem garantia de segurança industrial.
O teste de integração usa MySQL descartável, não o equipamento físico.
