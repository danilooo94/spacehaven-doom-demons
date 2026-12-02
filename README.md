# DOOM: Hell Invasion (`Demônios do DOOM & Fendas Infernais`)

Mod para **Space Haven (1.0.4+)** que adiciona as **Legiões Demoníacas do DOOM** (`modid=926000`) como uma facção/infestação hostil completa, coexistindo lado a lado com os Aliens em naves abandonadas (*Derelicts*) e abrindo **Fendas Infernais** dinâmicas nos setores!

## Elenco de Demônios Incluídos

1. **Imp Infernal (`cid=926011`)**: Ágil (~115 HP), ataca com garras flamejantes e dispara **Bolas de Fogo Infernal** à distância pelos corredores.
2. **Pinky Demon (`cid=926012`)**: Tanque de assalto (~185 HP) com **Investida Bull-Rush em alta velocidade (`Dash`)** que atropela tripulantes e robôs.
3. **Cacodemon (`cid=926013`)**: Esfera carmesim flutuante icônica de um olho esmeralda (~210 HP); paira sobre o convés e dispara **Orbes de Relâmpago Carmesim**.
4. **Baron of Hell (`cid=926014`)**: Lorde minotauro gigante de elite (~340 HP); desfere golpes devastadores e arremessa **Feixes de Plasma Esmeralda Infernal**.
5. **Hell Gore Nest (`cid=926015`)**: Ninho/Altar Infernal pulsante (~280 HP) que corrompe o piso ao redor, marca o território como zona hostil, invoca ondas de demônios e **projeta Portais Inter-Naves pelo espaço contra outras naves do setor**!
6. **Portal Dimensional do Inferno (`cid=926016`)**: Vórtice dimensional (~165 HP) aberto dentro de uma nave atingida por contágio inter-naves; se não for destruído a tempo (`50s` padrão), **amadurece e vira um novo Gore Nest permanente**, transformando a nave invadida em mais uma Nave Infestada!

## Mecânicas Principais

- **Infestação Infernal em Naves & Contágio Inter-Naves**:
  - *Derelicts* e até **naves NPC ativas** (`22%` padrão) podem abrigar uma infestação infernal viva com telemetria interna em tempo real.
  - Enquanto um **Gore Nest** estiver vivo em uma nave, ele dispara periodicamente um **Orbe de Fenda Infernal** visível cruzando o espaço (e o Mapa Tático) até outra nave do setor, abrindo um **Portal do Inferno** lá dentro sem despressurizar o casco.
  - Se uma nave NPC tiver toda a sua tripulação morta pelos demônios, ela cai para o Inferno: vira um *Derelict* Infestado com seu próprio **Gore Nest** e também começa a espalhar portais para as demais naves!
- **85 Sprites Pixel-Art Isométricos Customizados (Raymarching SDF 3D) & Cenário Infernal**: Todos os demônios possuem silhuetas esculpidas com sombreamento orgânico, contorno pixel-art do Space Haven, brilho emissivo (*full-lit*) de plasma/fogo infernal, animações de caminhada de 2 quadros alternados em 5 ângulos isométricos + espelhamento, além de **Selos de Pentagrama no Piso (`mid=926040`)** e **Totens de Crânio e Enxofre (`mid=926041`)** que banham os compartimentos infestados em luz carmesim mesmo sem energia elétrica na nave!
- **Zero Dano Estrutural por Projéteis Demoníacos**: As bolas de fogo e orbes de plasma ferem e queimam unidades sem abrir brechas no casco externo.
- **Espólios de Energia Argent**: Eliminar demônios e destruir *Gore Nests* rende **Hyperium, Energium, Células de Energia, Hastes/Blocos de Energia, Hyperfuel e Biomassa**, além de corpos dissecáveis na Mesa de Autópsia!

## Compilação e Instalação

```powershell
powershell -ExecutionPolicy Bypass -File .\build_and_install.ps1
```
