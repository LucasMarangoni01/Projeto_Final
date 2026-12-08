const test=require('node:test'),assert=require('node:assert/strict');
const {ativos,visiveis,nivel,pendentes,novosCriticos,requerReconhecimento,duracao,ordenar}=require('../src/main/resources/static/js/emergencia-adc.js');
const a=(chave,gravidade,situacao='ATIVO',reconhecidoEm=null)=>({chave,gravidade,situacao,reconhecidoEm});
test('histórico não dispara alarme e comunicação não é emergência ADC',()=>{
    const lista=ativos([a('1','CRITICO','RESOLVIDO'),a('2','SEM_COMUNICACAO')]);
    assert.equal(nivel(lista),'SEM_COMUNICACAO');assert.equal(pendentes(lista,new Set()).length,0);
});
test('crítico tem prioridade, reconhecimento não silencia, silenciar não afeta nova chave',()=>{
    const lista=[a('1','ATENCAO'),a('2','CRITICO','ATIVO','data')];
    assert.equal(pendentes(lista,new Set())[0].chave,'2');
    assert.equal(pendentes([a('1','ATENCAO')],new Set()).length,0);
    assert.equal(nivel([a('1','CRITICO'),a('2','EMERGENCIA')]),'EMERGENCIA');
    assert.equal(ordenar([a('1','ADVERTENCIA'),a('2','EMERGENCIA')])[0].chave,'2');
    assert.equal(pendentes(lista,new Set(['1','2'])).length,0);
    assert.equal(pendentes([...lista,a('3','CRITICO')],new Set(['1','2']))[0].chave,'3');
    assert.equal(novosCriticos(lista,new Set()).length,0);
    assert.equal(novosCriticos([a('3','CRITICO')],new Set(['3'])).length,1);
    assert.equal(novosCriticos([a('4','CRITICO')],new Set(['3'])).length,1);
    assert.equal(requerReconhecimento([{...a('5','CRITICO'),eventoId:5}]),true);
    assert.equal(requerReconhecimento([{...a('5','CRITICO','ATIVO','data'),eventoId:5}]),false);
    assert.equal(requerReconhecimento([a('sem-evento','CRITICO')]),false);
    assert.equal(duracao(3661),'1h 01min 01s');
    assert.equal(duracao(null),'Não disponível');
});

test('evento estabilizado permanece visível e reconhecível sem alarme ativo',()=>{
    const p={...a('7','CRITICO','PENDENTE_RECONHECIMENTO'),eventoId:7};
    assert.equal(visiveis([p]).length,1);
    assert.equal(ativos([p]).length,0);
    assert.equal(pendentes([p],new Set()).length,0);
    assert.equal(requerReconhecimento([p]),true);
    assert.equal(visiveis([{...p,reconhecidoEm:'data'}]).length,0);
    assert.equal(visiveis([a('8','CRITICO','RESOLVIDO')]).length,0);
});
