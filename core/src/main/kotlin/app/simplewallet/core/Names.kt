package app.simplewallet.core

/**
 * First names and family words that make an entry "Family & friends" (offline, normalised: ä -> ae, no accents).
 * German first, old and young, plus common Turkish, Arabic, Polish, Russian, Italian, Spanish and English names.
 * Left out on purpose: names that are also shops or everyday words (Otto, Ernst, Mark, Rose, Will, Bill, Hugo, Nur, Can…).
 */
internal object Names {
    val ALL: Set<String> = (
        "abdul abdullah abigail abla abuela abuelo achim adam adelheid adrian agata agnes agnieszka ahmed ahmet aiden " +
        "aischa aisha albert alejandro aleksandra aleksej alessandro alessia alex alexander alexandra alexei alexej " +
        "alfie alfred ali alina aline alma alois amalia amanda amca amelia amelie amir amira amy ana anastasia andre " +
        "andrea andreas andrei andrej andrew andrzej andy angela angelika angelina anita anja anke anna anne annegret " +
        "anneliese annemarie annette annika anthony antje anton antonia antonio archie arda armin arne arnold artem " +
        "arthur artjom artur ashley astrid ava axel aylin ayse aysel baba barbara baris bastian beata beate beatriz " +
        "becky ben benedikt benjamin benno berk bernd bernhard berta bertha berthold beth bettina betty bianca bilal " +
        "birgit bjoern bjorn bob bobby bodo boris brian brigitte bro bruder bruno burak burkhard buse callum carina " +
        "carl carla carlos carmen carola carolin caroline carsten cecilia celina cem chantal charles charlie charlotte " +
        "chiara chloe chris christa christel christian christina christine christoph christopher clara claudia " +
        "claudine claudio clemens connor constantin cornelia cousin cousine dad daddy dagmar daisy dan dana daniel " +
        "daniela danny daria dario darja dasha david davide dayi declan dede denise deniz dennis derya detlef diana " +
        "diego dieter dietmar dilara dimitri dirk dmitri dmitrij dominic dominik doris dorota dorothea dragan dustin " +
        "ebru edda eddie edeltraud edgar edith edward egon elena eleni elfriede elia eliane elias elif elisa elisabeth " +
        "elise elizabeth elke ella ellie elmar elsa else emanuel emely emil emilia emilie emilio emily emine emma emmi " +
        "emre enes enkel enkelin enno enrico enzo eren eric erich erik erika erna erwin esra esther ethan eugen eva " +
        "evelyn ewa ewald fabian fabienne fabio falk fatima fatma federica felicitas felix fenja ferdi ferdinand " +
        "fernando fin finja finn finnley florentine florian francesca francesco frank franka franz franziska freddie " +
        "frida frido frieda friederike friedhelm friedrich fritz furkan gabi gabriel gabriele galina georg george gerd " +
        "gerda gerhard gernot gert gertrud gesine gianni gina giorgia giovanni gisela gitte giulia giuseppe goran " +
        "gottfried gregor greta gretchen grete grossmutter grossvater grzegorz gudrun guenter guenther guido gunter " +
        "gustav hadi hagen hakan hamza hanna hannah hanne hannelore hannes hans harald harper harry hartmut hasan " +
        "hassan hasso hatice heather hedda hedwig heidi heidrun heike heiko heinrich heinz helen helene helga helge " +
        "helma helmut helmuth hendrik henning henri henriette henrike henry herbert hermann hermine hertha hilde " +
        "hildegard holger holly horst hubert huesseyin huseyin hussein ibrahim ida ignaz igor ilias ilona ilse ines " +
        "inge ingo ingolf ingrid inka insa irene irina iris irmgard isa isabel isabella ismail isolde ivan ivana " +
        "ivonne iwan iwona jack jacob jacqueline jake jakob jakub jamal james jamie jan jana janik janina janis jannik " +
        "jannis jasmin javier jayden jelena jen jennifer jenny jens jeremias jeremy jessica jessie jette jim jimmy " +
        "joachim joanna joao jochen joe joel joey johann johanna johannes john johnny jolina jona jonas jonathan jonte " +
        "jorge joscha jose josef josefine joseph josephine josh joshua jost josua juan judith juergen jule julia " +
        "julian juliane julie julius juna jupp jurgen jurij justus justyna jutta kaan kai kalle kamil karen karim " +
        "karin karl karla karlheinz karoline karsten kasia kaspar kasper katarina katarzyna kate katharina kathi " +
        "kathrin kathy katie katja katrin katrina kemal kerem kerstin kevin khaled khalid kiara kieran kilian kim " +
        "kimberly kirsten klara klaus klemens knut konrad konstantin krzysztof ksenia kuno kurt kyle laila lara " +
        "larissa lars lasse laura lauren laurin layla lea leah leander leif leila lena leni lennard lennart lenny leo " +
        "leon leonard leonhard leonie leopold levi leyla lia liam liane liebling liesel lieselotte lili lilian lilly " +
        "lily lina linda linus lio lisa lisbeth liz lizzy logan lorenz lorenzo lothar lotta lotte louis louisa luca " +
        "lucas lucia lucie lucy ludmila ludwig luis luisa luise luitpold luka lukas lukasz luke luna lutz lydia magda " +
        "magdalena magnus mahmoud mahmud maike maja malgorzata malik malte mama mami manfred manni manuel manuela mara " +
        "marcel marco marcus mareike marek marga margaret margarete margot margret maria mariam marianne marie " +
        "mariella marina mario marion marisa marius markus marlena marlene marlies marta martha martin martina marvin " +
        "mary maryam mascha masha mason mathias mathilda mathis matilda mats matteo matthew matthias mattis max " +
        "maximilian mechthild megan mehmet meike meinhard melanie melek melina melissa merle mert merve meryem mia " +
        "michael michaela michal michel michelle miguel mika mike mikey mila milan milena milla milos minna miriam " +
        "mirko mohamed mohammed molly mom mommy mona monika moritz muhammad mum mummy murat mustafa mutti nabil nadine " +
        "nadja nancy nastja natalia natalie natascha nathalie nathan neffe nele nelly nene nichte nick nicklas niclas " +
        "nico nicola nicole nicoletta nicolette niels nikita niklas niko nikolai nikolas nikolaus nils nina noah noel " +
        "noemi nonna nonno nora norbert norman nour nurcan oemer oezlem oksana ola olaf ole oleg olga oliver olivia " +
        "olli olly oma omar omer omi onkel onur opa opi oscar oskar oswald otmar ottilie ottmar ozan ozlem pablo paddy " +
        "paolo papa papi pascal pate patenkind patin patricia patrick paul paula paulette paulina pauline paulo pavel " +
        "pawel pedro peter petra philip philipp philippa phillip pia pietro pilar piotr pius poppy quentin quirin " +
        "rachel rafael rainer ralf ralph rami rania raphael raul rebecca rebekka regina reiner reinhard reinhold " +
        "renate rene resi ricarda ricardo richard rieke rita robert roberto robin roland rolf roman romina romy ronja " +
        "ronny rosalie rosalinde rosemarie rosie ruben rudi rudolf rui rupert ruth ryan sabine sabrina salma salvatore " +
        "sam samantha sami samir samuel sandra sandro sandy sara sarah sascha saskia scarlett schatz schatzi " +
        "schwaegerin schwager schwester schwiegermutter schwiegervater sean sebastian selim selin selina sepp sergei " +
        "sergej sergio serkan shaun sibel siegfried siegmund sigi sigrid sigrun sila silas silke silvia simon simone " +
        "sina sis soeren sofia sofie songul sonja sophia sophie soren stefan stefanie stefano stefen steffen stella " +
        "stephan stephanie steve steven susan susanne susi svea sven svenja svetlana swetlana tabea tamara tanja tante " +
        "tarek tarik tatiana tatjana teresa teyze thea thekla theo theodor theresa thies thilo thomas thorsten tiago " +
        "till tillmann tilo tim timo tina tino tjark tobias tom tomasz tommy toni tony torben torsten tristan trude " +
        "tyler udo ulf uli ulla ulli ulrich ulrike umut undine uroma uropa ursel ursula uschi uta ute uwe valentin " +
        "valentina valerie vanessa vati veit vera verena vesna victor victoria viktor viktoria vincent vincenzo " +
        "vinzent vladimir volkan volker vroni waldemar walid walter waltraud wendelin wenzel werner wiebke wilfried " +
        "wilhelm willi william willy wilma winfried wladimir wojciech wolf wolfgang wolfram xaver xenia yannick yannik " +
        "yara yasemin yasin yasmin yasser yelena youssef yuri yusuf yvette yvonne zahra zainab zbigniew zeno zeynep " +
        "ziad zoe zoey zofia zoran "
        ).split(' ').filter { it.isNotBlank() }.toSet()
}
