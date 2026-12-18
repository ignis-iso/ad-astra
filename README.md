# Ad Astra

Mod Fabric, só no cliente, para Minecraft 26.3 e 26.4 (compilado contra a 26.4.1, roda na 26.4 e na 26.4.1). Troca as estrelas aleatórias do vanilla pelo céu de verdade, no mesmo estilo de quadradinhos do vanilla:

- **As estrelas das constelações nas posições reais.** Não há linhas nem desenhos. São cerca de 250 estrelas famosas em 48 constelações (Órion, Cruzeiro do Sul, Escorpião, Ursa Maior, Plêiades…). O tamanho e o brilho vêm da magnitude, e a cor vem do índice B−V: Betelgeuse e Antares alaranjadas, Rigel e Spica azuladas.
- **A Via Láctea**, desenhada com milhares de pontinhos ao longo do plano da galáxia. Fica mais densa e quente em Sagitário, e tem a Grande Fenda escura entre Cisne e Sagitário.
- **Um céu sem poluição luminosa:** cerca de 6.000 estrelas fracas de fundo, até a magnitude 6,5 (o limite do olho num céu escuro). As fracas são muito mais numerosas que as brilhantes e ficam mais densas perto da Via Láctea, como no céu de verdade.
- **Zoom:** com a luneta ou mods de zoom, as estrelas crescem, mas menos que o resto: com zoom de 10× ficam umas 3× maiores, em vez de virarem quadradões como no vanilla (`zoomGrowth`).
- **Estações:** as estrelas giram uma volta por ano em relação ao sol, então cada época tem suas constelações à meia-noite. Se o [Orbits](https://github.com/ignis-iso/orbits) estiver instalado, ele já faz isso, e o Ad Astra deixa com ele.

O caminho do sol no Minecraft pode ser lido de dois jeitos (`frame` na configuração):

- **`equator`**: o caminho do sol é o equador celeste. O céu gira em torno da Polar, que fica no horizonte norte, com o Cruzeiro do Sul no sul.
- **`ecliptic`**: o caminho do sol é a eclíptica, como no céu real. O sol, a lua e os planetas do Orbits passam pelas constelações do zodíaco: Júpiter em Touro aparece ao lado de Aldebarã, e Marte em Sagitário aparece dentro da Via Láctea. Como o Minecraft não tem inclinação do eixo, o céu gira em torno do polo da eclíptica, em Dragão, e a Polar dá voltas a 23° dele.
- **`auto`** (padrão): `ecliptic` com o Orbits instalado, `equator` sem ele.

## Configuração: `config/adastra.json`

| campo | padrão | o que faz |
|---|---|---|
| `sky` | `adastra:earth` | qual céu mostrar |
| `starSize` | 1.0 | tamanho das estrelas (0.25 a 4) |
| `starBrightness` | 1.0 | brilho das estrelas (0 a 3) |
| `milkyWay` | 1.0 | brilho da Via Láctea; 0 esconde |
| `backgroundStars` | true | estrelas fracas aleatórias |
| `starColors` | true | estrelas coloridas; `false` deixa todas brancas como no vanilla |
| `zoomGrowth` | 0.5 | quanto as estrelas crescem no zoom: 0 não crescem, 1 crescem como no vanilla |
| `frame` | `auto` | `equator`, `ecliptic` ou `auto` (veja acima) |
| `seasons` | true | o céu muda ao longo do ano (com o Orbits, quem faz isso é ele) |
| `yearLength` | 96 | dias do Minecraft num ano |

Comandos: `/adastra sky [id]` lista ou troca o céu, `/adastra star <nome>` diz onde uma estrela está, `/adastra reload` relê a configuração e os céus.

## Suas próprias estrelas

Um céu é um JSON com uma estrela por linha. Coloque-o em `config/adastra/skies/<nome>.json` (o id é `<nome>`) ou num resource pack, em `assets/<namespace>/adastra/skies/<nome>.json` (o id é `<namespace>:<nome>`). Depois rode `/adastra reload` e `/adastra sky <id>`.

Para **acrescentar** estrelas ao céu real, inclua-o:

```json
{
	"name": "Meu céu",
	"include": ["adastra:earth"],
	"stars": [
		{"name": "Estrela da Base", "ra": 6.0, "dec": 10.0, "mag": -1.0, "color": "#FF8080"}
	]
}
```

Para **um céu todo seu**, deixe de fora o `include`.

Campos de uma estrela:

- `ra`: ascensão reta, em horas (0 a 24);
- `dec`: declinação, em graus;
- `mag`: magnitude (menor é mais brilhante);
- `bv`: o índice de cor, ou `color` para uma cor exata;
- `name` e `constellation`.

Os blocos `milkyWay` (`enabled`, `points`, `brightness`, `width`, `seed`, `color`, `core`, `rift`) e `background` (`count`, `seed`, `brightest`, `faintest`) são opcionais. Quando faltam, vêm do céu incluído. O arquivo [`earth.json`](src/main/resources/assets/adastra/adastra/skies/earth.json) serve de exemplo completo.

## Compilar

```
./build-all.sh                         # os dois jars, em build/libs
./gradlew test -Pmc=26.3               # testes de unidade
./gradlew runClientGameTest -Pmc=26.3  # abre o jogo e tira fotos do céu (build/run/clientGameTest/screenshots)
./gradlew runClientGameTest -Pmc=26.3 -PextraMods=/caminho/orbits.jar,/caminho/nimbus.jar  # o mesmo, junto com outros mods
./gradlew runClientGameTest -Pmc=26.4.1 -PgraphicsBackend=opengl  # na 26.4.1: no Vulkan, o jogo de teste trava na tela de carregamento com drivers NVIDIA, com ou sem o mod
```
