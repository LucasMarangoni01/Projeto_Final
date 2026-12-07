'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const app = require('../src/main/resources/static/dashboard-monitoramento.js');
const root = path.resolve(__dirname, '..');
const html = fs.readFileSync(path.join(root,
    'src/main/resources/templates/home/index.html'), 'utf8');
const css = fs.readFileSync(path.join(root,
    'src/main/resources/static/dashboard-monitoramento.css'), 'utf8');
const script = fs.readFileSync(path.join(root,
    'src/main/resources/static/dashboard-monitoramento.js'), 'utf8');

function item(id, codigo, prioridade, ordemOriginal) {
    return {id, ordemOriginal, estado:{codigo, prioridade}};
}
test('um vazamento suspeito fica acima dos normais', () => {
    const original = [item('1','NORMAL',0,0),item('2','SUSPEITA',90,1)];
    assert.deepEqual(app.ordenarPorPrioridade(original).map(x=>x.id), ['2','1']);
});
test('duas flanges criticas sao priorizadas e mantem ordem estavel', () => {
    const original = [
        item('1','NORMAL',0,0),item('2','DANIFICADA',95,1),
        item('3','SUSPEITA',90,2),item('4','DANIFICADA',95,3)
    ];
    assert.deepEqual(app.ordenarPorPrioridade(original).map(x=>x.id),
        ['2','4','3','1']);
});
test('monitoramento consulta apenas estados reais e nao gera cenarios',()=> {
    assert.equal(app.simularEstado,undefined);
    assert.ok(!html.includes('id="abrirSimulacao"'));
    assert.ok(!html.includes('id="caModalTeste"'));
    assert.ok(script.includes("fetch('/api/monitoramento/eventos'"));
    assert.ok(!script.includes("method:'POST'"));
    assert.equal(app.CRITICOS.has('FALHA_SENSOR'),false);
});
test('mapa e cards tem pontos identificaveis e estado renderizado', () => {
    assert.match(html,/class="plant-flange"/);
    assert.match(html,/class="fc dashboard-flange-card"/);
    assert.match(html,/data-visual-state=\$\{flange.estadoVisual.codigo\}/);
    assert.match(html,/class="plant-alert-wave"/);
    assert.match(html,/class="fc-alert-icon"/);
    assert.match(script,/card.scrollIntoView/);
    assert.match(script,/container.scrollBy/);
    assert.match(script,/role="button"/.test(html) ? /ligarSelecao/ : /^NUNCA$/);
});
test('animacao somente em anel, luz e borda; acessivel sem movimento', () => {
    assert.match(css,/@keyframes pulse-red/);
    assert.match(css,/@keyframes critical-glow/);
    assert.match(css,/@keyframes alert-ring/);
    assert.match(css,/@keyframes critical-border-glow/);
    assert.match(css,/prefers-reduced-motion:reduce/);
    assert.match(css,/\.dashboard-flange-card\.is-selected/);
    assert.match(css,/html\[data-theme="light"\]/);
    assert.match(script,/recebidos\.forEach/);
});

test('os estados de leitura aparecem sem alarmes vermelhos indevidos', () => {
    for (const codigo of ['SEM_SENSOR', 'NAO_INSTALADO',
            'AGUARDANDO_DADOS', 'LEITURA_DESATUALIZADA']) {
        assert.match(script, new RegExp(codigo));
        assert.match(css, new RegExp('data-visual-state="' + codigo + '"'));
        assert.equal(app.CRITICOS.has(codigo), false);
    }
    assert.equal(app.PROBLEMAS.has('AGUARDANDO_DADOS'),false);
    assert.equal(app.PROBLEMAS.has('LEITURA_DESATUALIZADA'),true);
});

test('faixas ADC possuem classificação real e distinta de falha de comunicação',()=>{
    assert.ok(app.CRITICOS.has('ADC_CRITICO'));
    assert.ok(app.PROBLEMAS.has('ADC_ATENCAO'));
    assert.ok(!app.CRITICOS.has('ADC_ATENCAO'));
    assert.ok(!app.CRITICOS.has('LEITURA_DESATUALIZADA'));
    for(const codigo of ['ADC_NORMAL','ADC_ATENCAO','ADC_CRITICO'])assert.match(css,new RegExp('data-visual-state="'+codigo+'"'));
});

test('cor cadastral não substitui estado calculado do mapa',()=>{
    assert.doesNotMatch(css,/\.plant-flange\[data-alarm-active="false"\]\[data-status="NORMAL"\] \.plant-status-ring/);
    assert.match(css,/\.plant-flange\[data-visual-state="ADC_ATENCAO"\] \.plant-status-ring\{fill:#eab308/);
});
