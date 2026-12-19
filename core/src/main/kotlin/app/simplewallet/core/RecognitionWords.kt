package app.simplewallet.core

/**
 * More words for [Recognition] (19 Dec picks 1A, 2A, 9A): dishes, drinks, everyday items, places and services in all
 * 8 app languages (English, German, Spanish, French, Italian, Polish, Portuguese, Turkish). Words of every language
 * always count, whatever the app language. Written the natural way ("Käsespätzle", "gözleme"); [Recognition.normalise]
 * turns them into keys when loaded. Phrases are written joined ("streetfood"): typed "Street food" is tried joined too.
 */
internal object RecognitionWords {
    /**
     * Dish, food and product words. They decide only when no shop, restaurant or place word in the text does
     * (pick 3A): "Pizza Lidl" is Groceries, "Pizza Luigi" Eating out.
     */
    val ITEMS: Map<String, String> = mapOf(
        "coffee" to listOf(
            // DE / EN
            "brezel breze laugenbrezel laugenstange franzbrötchen berliner krapfen donut donuts doughnut muffin muffins cookie cookies kuchen torte tortenstück apfelstrudel strudel zimtschnecke streuselkuchen bienenstich käsekuchen cheesecake brownie brownies belegtesbrötchen brötchen croissants cinnamonroll scone scones bagel bagels sandwich toastie",
            "flatwhite americano mocha mokka chai chailatte matcha matchalatte frappe frappuccino icedcoffee eiskaffee cappucino milchkaffee kakao heißeschokolade hotchocolate smoothie milkshake bubbletea",
            // ES / FR / IT
            "cafeconleche cortado carajillo churro napolitana ensaimada magdalena bollería tostada",
            "cafécrème caféaulait painauchocolat chocolatine painauraisins madeleine macaron macarons éclair viennoiserie",
            "caffè caffelatte cornetto brioche sfogliatella cannolo cannoli maritozzo macchiato",
            // PL / PT / TR
            "kawa pączek pączki drożdżówka obwarzanek rogal",
            "galão bica pasteldenata pastéisdenata pastel queque",
            "simit poğaça açma kahve çay baklava künefe lokum"
        ).joinToString(" "),
        "eat" to listOf(
            "currysuppe ramensuppe misosuppe misosoup wantansuppe tomyum tomkhagai greencurry redcurry massaman pekingsuppe sushibox sushiroll californiaroll insideout bentobox katsucurry kaarage karaage chickenkatsu pulledchicken chickenwrap falafelteller falafelwrap halloumiwrap gyrosteller souvlakiteller tzatziki moussaka spanakopita baklavas cevapcici ćevapi pljeskavica burek börekçi pidesalonu lahmacunsalonu shakshuka sabich mansaf kofta kofte dolma sarma imambayildi karniyarik mercimek mercimekçorbası çorba chorba ezogelin hünkarbeğendi tavukdöner etdöner tavukşiş şiş adanakebap urfakebap beyti alinazik "+
            "carnitas carneasada tamales tostadas chilaquiles elote guacamole ceviche arepa arepas pupusas cachapa asado milanesa choripan locro "+
            "fishtacos clamchowder lobsterroll cheesesteak philly cornedbeef pastrami reuben clubsandwich blt grilledcheese macandcheese mac&cheese meatloaf porkchop sundae "+
            "gnocchetti pappardelle orecchiette paccheri amatriciana cacioepepe pesto parmigiana vitellotonnato caprese polenta frittata supplì porchetta "+
            "bœufbourguignon coqauvin confit magret tartare steaktartare blanquette choucroute andouillette crêperie galettecomplète saladeniçoise nicoise "+
            "pastaflora bitoque arrozdepato caldoverde cozido polvo sardinhas leitão "+
            "naleśniki krokiety kopytka knedle flaki gulasz placekpozbójnicku żeberka kaszanka oscypek "+
            "currywurstpommes bratwurstbrötchen leberkäsbrötchen schnitzelbrötchen hamburgerbrötchen pizzaschnitte pizzastück pizzaslice slice",
            // German dishes
            "schnitzel wienerschnitzel jägerschnitzel bratwurst rostbratwurst weißwurst frikadelle frikadellen bulette buletten schweinebraten sauerbraten roulade rouladen gulasch gulaschsuppe spätzle käsespätzle maultaschen flammkuchen haxe schweinshaxe leberkäse leberkässemmel kaiserschmarrn knödel semmelknödel reibekuchen kartoffelpuffer bratkartoffeln eisbein fischbrötchen backfisch schaschlik dönerteller dönerbox pommesbude",
            // Turkish and Middle East
            "dürüm lahmacun pide falafel shawarma schawarma gyros souvlaki pita halloumi hummus meze mezze iskender adana köfte çiğköfte manti mantı börek gözleme kumpir kebap kokoreç tantuni",
            // Mexican and American
            "burrito burritos taco tacos quesadilla nachos enchilada enchiladas fajitas cheeseburger hamburger hamburguesa chickenburger nuggets chickennuggets wings chickenwings hotdog hotdogs fries frenchfries fishandchips steak ribs spareribs bbq barbecue brisket pulledpork",
            // Asian
            "ramen pho udon soba bao dimsum dumplings gyoza wantan wonton frühlingsrolle frühlingsrollen springroll springrolls padthai curry tikka tikkamasala butterchicken biryani naan tandoori samosa bibimbap kimchi bulgogi poke pokebowl sashimi maki nigiri tempura teriyaki yakitori okonomiyaki takoyaki onigiri katsu tonkatsu donburi bento chowmein friedrice gebratenenudeln pekingente hotpot banhmi laksa satay nasigoreng bamigoreng rendang",
            // Spanish and Portuguese
            "tapas pintxos paella patatasbravas churros gazpacho empanada empanadas croquetas bocadillo montadito calamares pulpo francesinha bacalhau bifana prego feijoada picanha churrasco rodízio açaí coxinha moqueca",
            // French and Swiss
            "crêpe crêpes galette raclette fondue quiche croquemonsieur ratatouille bouillabaisse cassoulet tartiflette moulesfrites steakfrites entrecôte",
            // Italian
            "bruschetta antipasti antipasto carbonara bolognese lasagne lasagna risotto gnocchi ravioli tortellini spaghetti penne tagliatelle calzone focaccia piadina panino panini arancini tiramisu gelato ossobuco saltimbocca pinsa margherita pizzette",
            // Polish
            "pierogi pierogies żurek bigos gołąbki placki kotlet schabowy kotletschabowy barszcz rosół zapiekanka",
            // Drinks out
            "aperol spritz aperolspritz mojito caipirinha gintonic longdrink shots hefeweizen radler cerveza caña birra piwo bira bière"
        ).joinToString(" "),
        "groc" to listOf(
            "banane apfel birne trauben orangen zitronen gurke paprika karotten möhren brokkoli spinat pilze champignons knoblauch ingwer avocado müsli haferflocken cornflakes marmelade honig nutella aufstrich ketchup senf mayo gewürze olivenöl essig tee kaffeepulver hafermilch sojamilch tofu lachs thunfisch fischstäbchen tiefkühlgemüse chips nüsse schokolade süßigkeiten gummibärchen kekse waffeln "+
            "butter käse eier joghurt quark sahne wurst aufschnitt schinken salami hackfleisch fleisch kartoffeln zwiebeln tomaten äpfel bananen mehl zucker saft mineralwasser sprudel tiefkühlpizza tiefkühl klopapier toilettenpapier",
            "pastasauce cereal oats oatmeal jam peanutbutter honey crisps chocolate candy biscuits frozen tuna salmon sausages bacon ham tofu "+
            "milk bread eggs cheese yogurt yoghurt flour sugar rice bananas apples vegetables veggies fruit meat",
            "leche huevos queso mantequilla arroz harina azúcar fruta verdura verduras carne",
            "lait œufs oeufs fromage beurre riz farine sucre fruits légumes viande",
            "pane uova formaggio burro riso farina zucchero frutta",
            "mleko chleb jajka masło ryż mąka cukier owoce warzywa mięso",
            "leite pão ovos queijo manteiga farinha açúcar frutas",
            "süt ekmek yumurta peynir tereyağı pirinç şeker meyve sebze"
        ).joinToString(" ")
    )

    /** Places, shops, brands, meal words and services. They beat [ITEMS] words. */
    val MORE: Map<String, String> = mapOf(
        "coffee" to "backwerk ditsch steinecke merzenich konditorei patisserie pâtisserie pastelería pasticceria piekarnia cukiernia padaria pastelaria fırın pastane coffeeshop kawiarnia cafetería",
        "eat" to listOf(
            // places and meal words in 8 languages
            "restaurante ristorante restoran restauracja trattoria osteria taverna tavern bistro bistrot brasserie pub biergarten gasthaus gasthof wirtshaus brauhaus diner steakhouse grill burgerladen foodtruck streetfood fastfood foodcourt mittagstisch tagesgericht mittagsmenü tagesmenü menü buffet allyoucaneat lieferdienst takeout",
            "cantina comedor almuerzo comida desayuno merienda déjeuner dîner petitdéjeuner cantine pranzo colazione aperitivo apericena obiad kolacja śniadanie stołówka barmleczny almoço jantar lanche pequenoalmoço lokanta yemek kahvaltı öğleyemeği akşamyemeği",
            // delivery apps and chains
            "foodora foodpanda pyszne yemeksepeti trendyolyemek ifood rappi menulog swiggy zomato mcdonald mcdo macdo mcdrive losteria blockhouse maredo popeyes arbys innout whataburger itsu yosushi pizzaexpress zizzi prezzo wetherspoon hippopotamus flunch buffalogrill 100montaditos goiko vips ginos fostershollywood rossopomodoro spontini autogrill sbarro dodopizza maxburgers"
        ).joinToString(" "),
        "groc" to "supermarché supermarkt lacompra mercado frutería carnicería pescadería boucherie épicerie fromagerie marché salumeria macelleria alimentari mercato spesa zakupy spożywczy warzywniak mercearia talho açougue hortifruti compras manav kasap bakkal pazar bim şok a101 lewiatan stokrotka eurospin intermarché superu hyperu minipreço",
        "drug" to "zahnbürste zahnpasta duschgel deo deodorant seife sonnencreme rasierer rasierklingen tampons binden champú jabón pastadedientes desodorante dentifrice savon shampooing dentifricio sapone bagnoschiuma pastadozębów mydło szampon pastadedentes sabonete dişmacunu sabun şampuan",
        "beauty" to "maniküre pediküre massage kosmetikstudio wimpern augenbrauen makeup lippenstift mascara parfum parfüm perfume profumo perfumy barbería coiffure barbiere cabeleireiro berber manicura manucure",
        "sport" to "gimnasio salledesport palestra siłownia sporsalonu pilates crossfit tennis padel pádel golf skipass fußball fußballverein schwimmen piscina piscine havuz kletterhalle boulderhalle boxen kampfsport",
        "edu" to "kursgebühr lehrbuch schulbuch schulbücher schulsachen studiengebühr universidad université università uniwersytet universidade matrícula colegio escuela école scuola szkoła escola okul dershane curso cours corso duolingo babbel skillshare masterclass",
        "kids" to "kinderbetreuung tagesmutter guardería crèche przedszkole żłobek kreş babysitting nanny kinderwagen schnuller babynahrung hipp milupa aptamil pannolini pañales pieluchy fraldas bebekbezi lego playmobil juguetes jouets giocattoli zabawki brinquedos oyuncak",
        "gifts" to "regalo cadeau prezent presente hediye blumen blumenstrauß flowers bouquet flores fleurs fiori kwiaty çiçek",
        "donate" to "donación donazione darowizna bağış doação kollekte ärzteohnegrenzen wwf greenpeace amnesty",
        "fees" to "comisión frais commissione prowizja opłata comissão masraf überziehungszinsen sollzinsen atmfee",
        "taxpaid" to "impuesto impuestos impôt impôts imposte podatek vergi imposto counciltax propertytax taxefoncière",
        "car" to "parkplatz parkuhr parkschein maut vignette péage peaje pedaggio portagem aparcamiento parcheggio parkowanie otopark estacionamento autowaschanlage autolavado lavado otoyıkama mecánico meccanico mechanik kfzversicherung",
        "transport" to "fahrschein monatskarte wochenkarte einzelfahrt billete billet biglietto bilhete bilet autobus tranvía tramway otobüs dolmuş vapur istanbulkart ztm mpk jakdojade cercanías taksi scooter escooter dott citibike vélib bicing carsharing sharenow",
        "fuel" to "gasolina gasolinera gasolio gazole carburant benzyna paliwo combustível akaryakıt lpg autogas opet petrolofisi",
        "travel" to "hostal albergo unterkunft ferienhaus camping campingplatz flughafen airport aeropuerto aéroport aeroporto lotnisko havalimanı vuelo volo voo uçak agoda trivago kayak opodo edreams lastminute pegasus turkishairlines sunexpress volotea transavia norwegian mietwagen rentalcar",
        "hobby" to "cine sinema teatro theatre concierto concert concerto koncert konser museo musée muzeum müze museu therme minigolf lasertag trampolinpark kartbahn billard darts karaoke disco diskothek nightclub eintritt",
        "pets" to "leckerli tierfutter pienso croquettes crocchette veterinario vétérinaire weterynarz veteriner aquarium terrarium vogelfutter",
        "shop" to "elektronik kopfhörer headphones ladekabel charger handyhülle phonecase laptop monitor drucker batterien glühbirne deko dekoration kerzen regenschirm koffer buch bücher book books libro libros livre livres książka kitap livro",
        "clothes" to listOf(
            "gürtel mütze schal handschuhe unterhose bluse stiefel sandalen badehose bikini anzug krawatte jogginghose leggings shorts dress trousers skirt boots sneakers socks underwear scarf gloves coat sweater jumper",
            "camisa camiseta pantalón pantalones zapatos zapatillas vestido chaqueta abrigo ropa vêtements chemise chaussures robe veste manteau vestiti camicia maglietta pantaloni scarpe giacca cappotto ubrania koszula koszulka spodnie buty kurtka sukienka roupa roupas calças sapatos casaco kıyafet gömlek pantolon ayakkabı elbise ceket",
            "mango massimodutti stradivarius lcwaikiki defacto koton mavi cropp sinsay celio promod calzedonia intimissimi tezenis benetton pimkie newyorker veromoda soliver bonprix peekcloppenburg breuninger"
        ).joinToString(" "),
        "games" to "playstationplus psplus battlenet blizzard eaplay ubisoft humblebundle genshin pubg leagueoflegends clashofclans candycrush juego juegos jeu jeux videojuego gioco giochi oyun jogo jogos",
        "subs" to "suscripción abbonamento subskrypcja abonament assinatura abonelik üyelik membership mitgliedschaft hbomax skyshowtime rakuten filmin deezer tidal microsoft365 office365 dropbox adobe canva nordvpn expressvpn zeitung newspaper nytimes substack",
        "family" to "madre padre abuela abuelo hermano hermana mère père grandmère grandpère frère sœur nonna nonno fratello sorella tata babcia dziadek siostra mãe pai avó avô irmão annem babam ablam abim kardeşim familia famille famiglia rodzina",
        "home" to "alquiler loyer affitto czynsz aluguel aluguer kira luz electricidad électricité elettricità bolletta prąd elektrik doğalgaz aidat hausgeld kaution handwerker klempner elektriker putzfrau reinigungskraft hausmeister müllgebühr heizöl pellets brico bricomarché koçtaş",
        "tel" to "handy handyrechnung handyvertrag mobilfunk prepaid simkarte dsl glasfaser wlan router telefonica congstar alditalk lebara lyca fonic otelo giffgaff freemobile yoigo masmovil windtre iliad turkcell türktelekom phonebill",
        "ins" to "versicherung haftpflicht haftpflichtversicherung hausrat hausratversicherung krankenversicherung zahnzusatzversicherung lebensversicherung rechtsschutz unfallversicherung insurance seguro seguros assurance mutuelle assicurazione ubezpieczenie polisa sigorta kasko allianz axa ergo huk hukcoburg devk generali debeka mapfre aviva geico statefarm",
        "health" to "ibuprofen paracetamol aspirin aspirina medikamente hustensaft nasenspray pflaster vitamine vitamins zahnreinigung physiotherapie psychotherapie therapie arzneimittel medicamento medicamentos médecin médicament médicaments medico lekarz leki dentysta ilaç doktor hastane remédio optica opticien ottico okulary glasses kontaktlinse klinik klinika clínica notaufnahme impfung vaccine"
    )

    /** Received money in the 6 newer languages (pick 9A). Same keys as Recognition's IN_WORDS. */
    val IN_MORE: Map<String, String> = mapOf(
        "income" to "salario sueldo nómina salaire paie stipendio wynagrodzenie pensja wypłata salário ordenado maaş",
        "in_bonus" to "aguinaldo pagaextra pagasextra tredicesima premia décimoterceiro ikramiye",
        "in_ben" to "subsidio prestación paro allocation allocations caf chômage sussidio assegno zasiłek świadczenie emerytura renta subsídio aposentadoria emekli emeklilik",
        "in_tax" to "devolución hacienda remboursementimpôt rimborsoirpef zwrotpodatku reembolsoirs vergiiadesi",
        "in_gift" to "regalo cadeau prezent presente hediye",
        "in_sold" to "vendido vendu venduto sprzedane sprzedaż sattım",
        "in_int" to "intereses dividendo intérêts dividende interessi odsetki dywidenda juros faiz temettü",
        "in_side" to "freelancer zlecenie bico",
        "in_rent" to "inquilino locataire inquilinoaffitto najemca kiracı"
    )

    /** Refund words in the 6 newer languages (pick 9A). */
    val REFUND_MORE = listOf("reembolso", "devolucion", "remboursement", "rembourse", "rimborso", "reso", "zwrot", "estorno", "devolucao", "iade")
}
