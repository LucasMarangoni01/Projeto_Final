document.addEventListener('DOMContentLoaded',()=>{
    const panel=document.querySelector('[data-telemetria-panel]');
    const targets=[...document.querySelectorAll('[data-telemetria-flange]')];
    if(!panel&&!targets.length)return;
    const get=k=>panel?.querySelector('[data-t-'+k+']');
    const labels={CONECTADO:'Conectado',AGUARDANDO_DADOS:'Aguardando dados',SEM_COMUNICACAO:'Sem comunicação',FAIXA_ADVERTENCIA:'Faixa de advertência',FAIXA_EMERGENCIA:'Faixa de emergência',ADVERTENCIA:'Advertência',EMERGENCIA:'Emergência',FAIXA_ATENCAO:'Faixa demonstrativa de atenção',FAIXA_ELEVADA:'Faixa demonstrativa elevada',FAIXA_ABAIXO_DO_LIMITE:'Retorno abaixo do limite demonstrativo',COMUNICACAO_INICIADA:'Comunicação iniciada',COMUNICACAO_INTERROMPIDA:'Comunicação interrompida',COMUNICACAO_RESTABELECIDA:'Comunicação restabelecida',ATENCAO:'Faixa de atenção',ELEVADA:'Faixa elevada',ABAIXO_DO_LIMITE:'Abaixo do limite demonstrativo',NAO_CONFIGURADO:'Faixas não configuradas'};
    const date=v=>v?new Date(v).toLocaleString('pt-BR'):'—';
    const el=(tag,txt,cls)=>{const n=document.createElement(tag);if(txt!=null)n.textContent=txt;if(cls)n.className=cls;return n;};
    let selected=null,busy=false,active=[];
    const select=get('select');
    select?.addEventListener('change',()=>{selected=select.value||null;refresh();});
    function renderAlerts(alerts){
        const list=Array.isArray(alerts)?alerts:[];
        const host=get('alerts');if(!host)return;
        host.replaceChildren(...list.map(a=>{
            const row=el('article',null,'fg-t-alert');row.dataset.gravidade=a.gravidade;row.dataset.ativo=String(a.situacao==='ATIVO');row.dataset.pendente=String(a.situacao==='PENDENTE_RECONHECIMENTO');
            row.append(el('strong',a.codigo+' · '+({EMERGENCIA:'ADC emergência',ADVERTENCIA:'ADC advertência',CRITICO:'ADC crítico',ATENCAO:'ADC atenção',SEM_COMUNICACAO:'Sem comunicação',INFORMATIVO:'Informativo'}[a.gravidade]||a.gravidade)),
                el('span',({ATIVO:'ATIVO',PENDENTE_RECONHECIMENTO:'AGUARDANDO RECONHECIMENTO',HISTORICO:'HISTÓRICO',RESOLUCAO_REGISTRADA:'RESOLUÇÃO REGISTRADA',RESOLVIDO:'RESOLVIDO',RECLASSIFICADO:'RECLASSIFICADO POR CONFIGURAÇÃO',FAIXA_ALTERADA:'FAIXA ALTERADA',HISTORICO_SEM_CONFIRMACAO:'HISTÓRICO · SEM CONFIRMAÇÃO'}[a.situacao]||a.situacao)),
                el('span','Área: '+a.flanges.map(f=>f.nome).join(', ')),
                el('span',(a.gravidade==='SEM_COMUNICACAO'?'Último ADC: ':'ADC: ')+(a.valor??'—')+' · '+date(a.horario)),
                el('p',a.descricao));if(a.reconhecidoEm)row.append(el('span','Reconhecido em '+date(a.reconhecidoEm)));if(a.situacao==='ATIVO')row.append(el('span','Última comunicação: '+date(a.ultimaComunicacao)));return row;
        }));
        if(!list.length)host.append(el('p','Nenhum alerta ADC registrado.','fg-t-caption'));
        active=list.filter(a=>a.situacao==='ATIVO');

    }
    function chart(samples,device){
        const svg=get('chart');if(!svg)return;
        const ns='http://www.w3.org/2000/svg',node=(tag,attrs,txt)=>{const e=document.createElementNS(ns,tag);for(const[k,v]of Object.entries(attrs))e.setAttribute(k,v);if(txt)e.textContent=txt;return e;};
        svg.replaceChildren();
        [0,256,512,768,1023].forEach(v=>{const y=155-v/1023*140;svg.append(node('line',{x1:45,x2:625,y1:y,y2:y,stroke:'currentColor',opacity:'.15'}),node('text',{x:39,y:y+4,'text-anchor':'end','font-size':10,fill:'currentColor'},String(v)));});
        if(device&&Number.isInteger(device.limiteAviso)&&Number.isInteger(device.limiteElevado)){
            for(const [limite,cor,rotulo] of [[device.limiteAviso,'#d6a326','Atenção'],[device.limiteAdvertencia,'#f97316','Advertência'],[device.limiteElevado,'#ef4444','Crítico'],[device.limiteEmergencia,'#b91c1c','Emergência']].filter(x=>Number.isInteger(x[0]))){
                const y=155-limite/1023*140;
                svg.append(node('line',{x1:45,x2:625,y1:y,y2:y,stroke:cor,'stroke-dasharray':'5 4','stroke-width':1.5}),
                    node('text',{x:620,y:y-3,'text-anchor':'end','font-size':10,fill:cor},rotulo+' '+limite));
            }
        }
        if(!samples.length){svg.append(node('text',{x:335,y:85,'text-anchor':'middle',fill:'currentColor','font-size':14},'Nenhuma amostra nesta sessão'));return;}
        const pts=samples.map((a,i)=>[45+(samples.length===1?290:i/(samples.length-1)*580),155-a.valor/1023*140]);
        svg.append(node('polyline',{points:pts.map(p=>p.join(',')).join(' '),fill:'none',stroke:'#38a5ec','stroke-width':2.5}));
        const [x,y]=pts[pts.length-1];svg.append(node('circle',{cx:x,cy:y,r:4,fill:'#38a5ec'}));
        svg.setAttribute('aria-label','Última leitura ADC: '+samples[samples.length-1].valor);
    }
    function render(d){
        for(const t of targets){
            const list=d.sensores.filter(s=>s.flanges.some(f=>String(f.id)===t.dataset.telemetriaFlange));
            t.textContent=list.length?list.map(s=>s.codigo+' · '+labels[s.comunicacao]+' · '+(labels[s.faixa]||'Faixa não avaliada')+' · ADC '+(s.leitura??'—')+' · '+date(s.ultimaComunicacao)).join(' | '):'Sem telemetria Arduino vinculada';
        }
        if(!panel)return;
        get('status').textContent='Atualizado às '+new Date().toLocaleTimeString('pt-BR');
        const counts=[['Conectados',d.conectados],['Aguardando',d.aguardando],['Sem comunicação',d.semComunicacao],['Flanges associadas',d.flangesMonitoradas],['Flanges sem sensor',d.flangesSemSensor]];
        get('kpis').replaceChildren(...counts.map(([name,n])=>{const v=el('div');v.append(el('strong',n),el('span',name,'fg-t-caption'));return v;}));
        const old=select.value;select.replaceChildren(...d.sensores.map(s=>{const o=el('option',s.codigo+' · '+s.nome);o.value=s.id;return o;}));
        if(d.selecionado!=null){select.value=String(d.selecionado);selected=select.value;}else selected=null;
        
        const device=d.sensores.find(s=>String(s.id)===select.value);
        get('reading').textContent=device?labels[device.comunicacao]+' · Última leitura ADC: '+(device.leitura??'—')+' · '+date(device.ultimaComunicacao):'Nenhum sensor vinculado disponível';
        get('chart').dataset.faixa=device?.faixa||'';
        get('reading').dataset.faixa=device?.faixa||'';
        chart(d.historico,device);
        get('devices').replaceChildren(...d.sensores.map(s=>{const row=el('div',null,'fg-t-row'),status=el('span',labels[s.comunicacao],'fg-t-state');status.dataset.state=s.comunicacao;row.dataset.faixa=s.faixa||s.comunicacao;row.append(el('strong',s.codigo+' · '+s.nome),status,el('span','ADC '+(s.leitura??'—')),el('span',date(s.ultimaComunicacao)),el('span',labels[s.faixa]||'Faixa não avaliada'),el('span','Área: '+s.flanges.map(f=>f.nome).join(', ')),el('span',s.limiteAviso==null||s.limiteElevado==null?'Limites ADC não configurados':'Inícios ADC: atenção '+s.limiteAviso+' · advertência '+(s.limiteAdvertencia??'não definida')+' · crítico '+s.limiteElevado+' · emergência '+(s.limiteEmergencia??'não definida')));return row;}));
        get('events').replaceChildren(...d.eventos.map(e=>{const row=el('div',null,'fg-t-row');row.append(el('strong',labels[e.tipo]||e.tipo),el('span',date(e.horario)),el('span',e.valor==null?'':'ADC '+e.valor));if(e.motivo)row.append(el('span','Reclassificação por configuração'));return row;}));
        if(!d.eventos.length)get('events').append(el('p','Nenhum evento registrado nesta sessão.','fg-t-caption'));
        renderAlerts(d.alertas);
        document.dispatchEvent(new CustomEvent('flangeguard:telemetria-atualizada',{detail:{ativos:active.length,alertas:active,naoAvaliado:d.sensores.some(s=>s.comunicacao!=='CONECTADO'||!s.faixa||s.faixa==='NAO_CONFIGURADO')||d.flangesSemSensor>0}}));
    }
    async function refresh(){
        if(busy||document.hidden)return;busy=true;
        try{
            const url='/api/monitoramento/telemetria'+(selected?'?sensor='+encodeURIComponent(selected):'');
            const r=await fetch(url,{credentials:'same-origin',cache:'no-store',redirect:'error',headers:{Accept:'application/json'}});
            if(r.status===404&&selected){selected=null;return;}
            if(!r.ok)throw Error('consulta');
            render(await r.json());
        }catch(_){document.dispatchEvent(new CustomEvent('flangeguard:telemetria-atualizada',{detail:{indisponivel:true}}));if(panel)get('status').textContent='Consulta indisponível; dados anteriores podem estar desatualizados.';targets.forEach(t=>t.textContent='Consulta de telemetria indisponível');}
        finally{busy=false;}
    }
    refresh();setInterval(refresh,3000);document.addEventListener('visibilitychange',()=>{if(!document.hidden)refresh();});document.addEventListener('flangeguard:adc-reconhecido',refresh);
});
