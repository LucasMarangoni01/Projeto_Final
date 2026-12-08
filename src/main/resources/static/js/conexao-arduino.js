document.addEventListener('DOMContentLoaded',()=>{
    const panel=document.querySelector('[data-arduino-panel]'),summary=document.querySelector('[data-arduino-summary]');if(!panel&&!summary)return;
    async function req(path,body){
        const opts={credentials:'same-origin',cache:'no-store',redirect:'error',headers:{Accept:'application/json'}};
        if(body!==undefined){const h=document.querySelector('meta[name=_csrf_header]')?.content,t=document.querySelector('meta[name=_csrf]')?.content;if(!h||!t)throw Error('Sessão indisponível. Atualize a página.');opts.method='POST';opts.headers[h]=t;opts.headers['Content-Type']='application/json';opts.body=JSON.stringify(body);}
        const res=await fetch('/api/arduino/'+path,opts);
        if(!res.ok)throw Error(res.status===403?'Acesso restrito a administrador local.':res.status===409?'Porta ou sensor já reservado. Desconecte a conexão correspondente.':'Não foi possível concluir. Confira cabo, cadastro e permissões.');
        return res.json();
    }
    if(summary){let busy=false;async function consultar(){if(busy||document.hidden)return;busy=true;try{const d=await req('resumo');summary.querySelector('[data-arduino-summary-title]').textContent=d.recebendo+' '+(d.recebendo===1?'Arduino recebendo dados':'Arduinos recebendo dados');summary.querySelector('[data-arduino-summary-detail]').textContent=d.aguardando+' aguardando · '+d.semComunicacao+' com falha · '+d.desconectados+' desconectados';}catch(_){summary.querySelector('[data-arduino-summary-title]').textContent='Conexões Arduino indisponíveis';summary.querySelector('[data-arduino-summary-detail]').textContent='Consulte o gerenciador local.';}finally{busy=false;}}consultar();setInterval(consultar,1500);return;}
    const $=n=>panel.querySelector('[data-arduino-'+n+']'),porta=$('porta'),sensor=$('sensor'),auto=$('auto'),acao=$('conectar'),detectar=$('detectar'),rows=$('rows');
    let estados=[],inventario=[],portas=[],busy=false,consultando=false,carregado=false;
    const labels={DESCONECTADO:'Desconectado',CONECTANDO:'Conectando',AGUARDANDO_LEITURA:'Aguardando primeira leitura',RECEBENDO_DADOS:'Recebendo dados',SEM_COMUNICACAO:'Sem comunicação',ERRO:'Verifique a conexão'};
    function opcoes(select,items,valor,rotulo,indisponivel=()=>false,preferido=null){
        const antigo=select.value,placeholder=document.createElement('option');placeholder.value='';placeholder.textContent=items.some(x=>!indisponivel(x))?'Selecione...':'Nenhum disponível';
        select.replaceChildren(placeholder,...items.map(x=>{const o=document.createElement('option');o.value=valor(x);o.textContent=rotulo(x);o.disabled=indisponivel(x);return o;}));
        if(antigo&&[...select.options].some(o=>o.value===antigo&&!o.disabled))select.value=antigo;else if(preferido)select.value=valor(preferido);else if(items.filter(x=>!indisponivel(x)).length===1)select.value=valor(items.find(x=>!indisponivel(x)));
    }
    function area(){const s=inventario.find(x=>String(x.id)===sensor.value);$('area').textContent=s?'Área: '+s.flanges.join(', '):'Escolha um sensor instalado, vinculado a uma flange ativa.';}
    function controles(){porta.disabled=busy;sensor.disabled=busy;auto.disabled=busy;detectar.disabled=busy;acao.disabled=busy||!carregado||!porta.value||!sensor.value;}
    function atualizarOpcoes(){
        const reservadas=estados.filter(e=>e.solicitado);
        const livres=portas.filter(p=>!reservadas.some(e=>e.porta.toLowerCase()===p.nome.toLowerCase()));
        const arduino=livres.filter(p=>/arduino/i.test(p.descricao||''));
        opcoes(porta,livres,x=>x.nome,x=>x.nome+' · '+x.descricao,()=>false,arduino.length===1?arduino[0]:null);
        const reservado=s=>reservadas.find(e=>e.sensorId===s.id);
        opcoes(sensor,inventario,x=>String(x.id),x=>x.codigo+' · '+x.nome+(reservado(x)?' — reservado em '+reservado(x).porta:!x.disponivel?' — '+x.motivo:''),x=>!x.disponivel||!!reservado(x));
        const avisos=inventario.filter(s=>!s.disponivel||reservado(s)).map(s=>s.codigo+': '+(reservado(s)?'reservado em '+reservado(s).porta:s.motivo));
        $('diagnostico').textContent=avisos.length?avisos.join(' | '):inventario.length?'Sensores disponíveis para conexão.':'Nenhum sensor compatível cadastrado. Abra Gestão de sensores.';
        area();controles();
    }
    const cel=(tr,txt)=>{const td=document.createElement('td');td.textContent=txt;tr.append(td);return td;};
    function render(){
        $('status').textContent=estados.filter(e=>e.estado==='RECEBENDO_DADOS').length+' recebendo dados';
        const existentes=new Map([...rows.children].map(r=>[r.dataset.id,r]));
        for(const e of estados){
            const id=String(e.sensorId);let tr=existentes.get(id);existentes.delete(id);
            if(!tr){tr=document.createElement('tr');tr.dataset.id=id;for(let i=0;i<6;i++)cel(tr,'');const btn=document.createElement('button');btn.className='fg-t-button';btn.type='button';btn.addEventListener('click',()=>agir(id));tr.children[5].append(btn);rows.append(tr);}
            const c=tr.children;c[0].textContent=e.porta;c[1].textContent=e.codigo||inventario.find(s=>s.id===e.sensorId)?.codigo||'Sensor #'+id;
            c[2].replaceChildren();const status=document.createElement('strong');status.dataset.state=e.estado;status.textContent=labels[e.estado]||e.estado;const msg=document.createElement('small');msg.textContent=e.mensagem;c[2].append(status,msg);
            c[3].textContent=(e.ultimaLeitura??'—')+' ADC';c[4].textContent=e.ultimaLeituraEm?new Date(e.ultimaLeituraEm).toLocaleString('pt-BR'):'—';
            const btn=c[5].firstChild;btn.textContent=e.solicitado?'Desconectar':'Selecionar';btn.disabled=busy;
        }
        existentes.forEach(e=>e.remove());
        if(!estados.length){const tr=document.createElement('tr');const td=cel(tr,'Nenhuma conexão registrada. Conecte um Arduino acima.');td.colSpan=6;rows.append(tr);}
        atualizarOpcoes();
    }
    async function consultar(){if(consultando||busy||document.hidden)return;consultando=true;try{const d=await req('estado');if(!busy){estados=d;carregado=true;render();}}catch(e){carregado=false;$('status').textContent='Consulta indisponível';$('msg').textContent=e.message;controles();}finally{consultando=false;}}
    async function dispositivos(){busy=true;controles();try{const d=await req('dispositivos');inventario=d.sensores;portas=d.portas;estados=await req('estado');carregado=true;$('msg').textContent='Lista atualizada.';}catch(e){$('msg').textContent=e.message;}finally{busy=false;render();}}
    async function agir(id){
        const e=estados.find(x=>String(x.sensorId)===id);if(!e||busy)return;
        if(!e.solicitado){if([...porta.options].some(o=>o.value===e.porta)&&!/arduino/i.test(portas.find(p=>p.nome===porta.value)?.descricao||''))porta.value=e.porta;if([...sensor.options].some(o=>o.value===id&&!o.disabled))sensor.value=id;auto.checked=e.automatica;area();controles();porta.focus();return;}
        busy=true;controles();try{await req(encodeURIComponent(id)+'/desconectar',{});estados=await req('estado');$('msg').textContent='Conexão desconectada. As demais permanecem ativas.';}catch(err){$('msg').textContent=err.message;}finally{busy=false;render();}
    }
    detectar.addEventListener('click',dispositivos);[porta,sensor,auto].forEach(x=>x.addEventListener('change',()=>{area();controles();}));
    acao.addEventListener('click',async()=>{if(busy||!carregado)return;busy=true;controles();try{await req('conectar',{porta:porta.value,sensorId:Number(sensor.value),automatica:auto.checked});estados=await req('estado');$('msg').textContent='Conexão solicitada.';auto.checked=false;}catch(e){$('msg').textContent=e.message;}finally{busy=false;render();}});
    dispositivos();setInterval(consultar,1500);
});
