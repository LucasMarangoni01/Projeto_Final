document.addEventListener('DOMContentLoaded',()=>{
    const panel=document.querySelector('[data-arduino-panel]');if(!panel)return;
    const $=n=>panel.querySelector('[data-arduino-'+n+']'),porta=$('porta'),sensor=$('sensor'),auto=$('auto'),acao=$('conectar'),detectar=$('detectar');
    let estado=null,inventario=[],busy=false,consultando=false,editado=false,selecionouGrafico=false;
    const labels={DESCONECTADO:'Desconectado',CONECTANDO:'Conectando',AGUARDANDO_LEITURA:'Porta aberta · aguardando leitura',RECEBENDO_DADOS:'Recebendo dados',SEM_COMUNICACAO:'Sem comunicação',ERRO:'Verifique a conexão'};
    async function req(path,body){
        const opts={credentials:'same-origin',cache:'no-store',redirect:'error',headers:{Accept:'application/json'}};
        if(body!==undefined){const h=document.querySelector('meta[name=_csrf_header]')?.content,t=document.querySelector('meta[name=_csrf]')?.content;if(!h||!t)throw Error('Sessão indisponível. Atualize a página.');opts.method='POST';opts.headers[h]=t;opts.headers['Content-Type']='application/json';opts.body=JSON.stringify(body);}
        const res=await fetch('/api/arduino/'+path,opts);
        if(!res.ok)throw Error(res.status===403?'Conexão disponível apenas para administrador no computador local.':res.status===409?'Já existe uma sessão. Desconecte antes de trocar.':'Não foi possível concluir. Confira o cabo, o sensor instalado e as permissões.');
        return res.json();
    }
    function opcoes(select,items,valor,rotulo){const antigo=select.value,placeholder=document.createElement('option');placeholder.value='';placeholder.textContent=items.length?'Selecione...':'Nenhum disponível';select.replaceChildren(placeholder,...items.map(x=>{const o=document.createElement('option');o.value=valor(x);o.textContent=rotulo(x);return o;}));if(antigo&&[...select.options].some(o=>o.value===antigo))select.value=antigo;else if(items.length===1)select.value=valor(items[0]);}
    function area(){const s=inventario.find(x=>String(x.id)===sensor.value);$('area').textContent=s?'Área: '+s.flanges.join(', '):'Nenhum sensor elegível. Associe um sensor a uma flange ativa.';}
    function controles(){const ativo=Boolean(estado?.solicitado);porta.disabled=ativo||busy;sensor.disabled=ativo||busy;auto.disabled=ativo||busy;detectar.disabled=busy;acao.disabled=busy||!estado||(!ativo&&(!porta.value||!sensor.value));acao.textContent=ativo?'Desconectar':'Conectar Arduino';}
    function render(e){estado=e;$('status').textContent=labels[e.estado]||e.estado;$('status').dataset.state=e.estado;$('msg').textContent=e.mensagem;
        $('valor').textContent=(e.ultimaLeitura??'—')+' ADC';$('hora').textContent=e.ultimaLeituraEm?'Última leitura: '+new Date(e.ultimaLeituraEm).toLocaleString('pt-BR'):'Nenhuma leitura nesta sessão.';
        if(!editado||e.solicitado){if(e.porta&&[...porta.options].some(o=>o.value===e.porta))porta.value=e.porta;else if(e.solicitado&&e.porta){const o=document.createElement('option');o.value=e.porta;o.textContent=e.porta+' · aguardando dispositivo';porta.append(o);porta.value=e.porta;}if(e.sensorId&&[...sensor.options].some(o=>o.value===String(e.sensorId)))sensor.value=String(e.sensorId);auto.checked=e.automatica;}
        if(e.estado==='RECEBENDO_DADOS'&&!selecionouGrafico){const s=document.querySelector('[data-t-select]');if(s&&[...s.options].some(o=>o.value===String(e.sensorId))){s.value=String(e.sensorId);s.dispatchEvent(new Event('change'));selecionouGrafico=true;}}
        area();controles();
    }
    async function consultar(){if(consultando||busy||document.hidden)return;consultando=true;try{render(await req('estado'));}catch(e){$('status').textContent='Consulta indisponível';$('msg').textContent=e.message;}finally{consultando=false;}}
    async function dispositivos(){busy=true;controles();try{const d=await req('dispositivos');inventario=d.sensores;opcoes(porta,d.portas,x=>x.nome,x=>x.nome+' · '+x.descricao);opcoes(sensor,d.sensores,x=>String(x.id),x=>x.codigo+' · '+x.nome);if(estado)render(estado);else area();}catch(e){$('msg').textContent=e.message;}finally{busy=false;controles();}}
    detectar.addEventListener('click',dispositivos);[porta,sensor,auto].forEach(x=>x.addEventListener('change',()=>{editado=true;area();controles();}));
    acao.addEventListener('click',async()=>{if(busy||!estado)return;busy=true;controles();try{const ativo=estado.solicitado;render(await req(ativo?'desconectar':'conectar',ativo?{}:{porta:porta.value,sensorId:Number(sensor.value),automatica:auto.checked}));editado=false;selecionouGrafico=false;}catch(e){$('msg').textContent=e.message;}finally{busy=false;controles();}});
    (async()=>{await dispositivos();await consultar();})();setInterval(consultar,1500);
});
