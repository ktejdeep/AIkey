package com.aikey.keyboard.typing

/** Fixed, ordered English vocabulary. No learned words or input history. */
internal object EnglishWords {
    // Prefer a two-word context over the last word alone.
    val next = mapOf(
        "i am going" to "to home there",
        "i am looking" to "for forward at",
        "i am so" to "sorry happy excited",
        "i would like" to "to a some",
        "would like to" to "know see meet",
        "how are you" to "doing today feeling",
        "how was your" to "day weekend trip",
        "what are you" to "doing going planning",
        "where are you" to "now going staying",
        "when will you" to "be arrive come",
        "are you going" to "to home out",
        "can you please" to "send help check",
        "please let me" to "know see check",
        "let me know" to "if when what",
        "thank you for" to "your the helping",
        "thank you so" to "much very",
        "thanks for the" to "update help information",
        "see you in" to "the a five",
        "see you tomorrow" to "morning at evening",
        "have a great" to "day weekend time",
        "looking forward to" to "seeing meeting hearing",
        "on my way" to "home to now",
        "i am on" to "my the a",
        "i will be" to "there back home",
        "i will call" to "you back tomorrow",
        "i have to" to "go work leave",
        "i hope you" to "are have feel",
        "i don't" to "know think have",
        "i would" to "like love be",
        "i feel" to "like better good",
        "i hope" to "you we it",
        "i'm going" to "to home there",
        "i'm sorry" to "for about I",
        "i'm on" to "my the a",
        "i'll be" to "there back home",
        "we are" to "going ready looking",
        "we can" to "meet go do",
        "we should" to "meet go talk",
        "what are" to "you we they",
        "what time" to "are is will",
        "how was" to "your the it",
        "how is" to "your the everything",
        "good morning" to "everyone how have",
        "good night" to "sleep sweet see",
        "happy birthday" to "to my dear",
        "happy new" to "year home beginning",
        "talk to you" to "later soon tomorrow",
        "call me" to "when back if",
        "send me" to "the a your",
        "pick up" to "the my some",
        "get back" to "to home soon",
        "running late" to "today for sorry",
        "well" to "done I that",
        "doing" to "well great today",
        "ready" to "to for now",
        "busy" to "right today with",
        "please send" to "me the your",
        "tomorrow" to "morning at evening",
        "today" to "at is I",
        "see you at" to "the home work",
        "i am" to "going not so",
        "i was" to "just going thinking",
        "i have" to "a been to",
        "i will" to "be call let",
        "i love" to "you this it",
        "i think" to "we you that",
        "i can" to "do help see",
        "i need" to "to a your",
        "i want" to "to a you",
        "you are" to "the so welcome",
        "are you" to "going free okay",
        "how are" to "you things we",
        "how do" to "you I we",
        "how about" to "you tomorrow we",
        "can you" to "please send help",
        "could you" to "please send tell",
        "will you" to "be come help",
        "do you" to "have want know",
        "did you" to "get see know",
        "would you" to "like please mind",
        "thank you" to "so for very",
        "thanks for" to "the your helping",
        "see you" to "soon tomorrow later",
        "let me" to "know see check",
        "let us" to "know go meet",
        "on my" to "way phone own",
        "on the" to "way phone weekend",
        "in the" to "morning afternoon evening",
        "to the" to "office store park",
        "going to" to "the be do",
        "want to" to "go see know",
        "need to" to "go get know",
        "have a" to "great good nice",
        "have to" to "go be get",
        "a great" to "day time weekend",
        "a good" to "day time idea",
        "a nice" to "day time weekend",
        "talk to" to "you me them",
        "looking forward" to "to",
        "as soon" to "as",
        "so much" to "for fun better",
        "what is" to "the your this",
        "i" to "am will have",
        "i'm" to "going so sorry",
        "i'll" to "be call see",
        "we" to "can are should",
        "you" to "can are have",
        "they" to "are have will",
        "he" to "is was will",
        "she" to "is was will",
        "it" to "is was will",
        "it's" to "a so not",
        "this" to "is morning weekend",
        "that" to "is was sounds",
        "is" to "the a it",
        "are" to "you we going",
        "am" to "going doing fine",
        "was" to "a the just",
        "be" to "there back able",
        "will" to "be you do",
        "would" to "like you be",
        "should" to "be we I",
        "can" to "you I we",
        "could" to "you I be",
        "do" to "you it not",
        "don't" to "know worry want",
        "did" to "you not it",
        "have" to "a to you",
        "has" to "been a the",
        "what" to "are is time",
        "when" to "are will you",
        "where" to "are is do",
        "why" to "are do not",
        "how" to "are is about",
        "who" to "is are will",
        "hello" to "there how world",
        "hi" to "there how everyone",
        "hey" to "there how everyone",
        "good" to "morning night evening",
        "great" to "job day news",
        "happy" to "birthday to new",
        "nice" to "to work day",
        "thank" to "you goodness everyone",
        "thanks" to "for so again",
        "please" to "let send call",
        "sorry" to "for about I",
        "going" to "to home there",
        "go" to "to home ahead",
        "get" to "back the it",
        "home" to "now soon today",
        "come" to "back over home",
        "coming" to "to home back",
        "meet" to "you at tomorrow",
        "meeting" to "at with tomorrow",
        "see" to "you the if",
        "call" to "me you back",
        "text" to "me you back",
        "send" to "me the it",
        "let" to "me us them",
        "let's" to "go meet do",
        "know" to "if when what",
        "think" to "about it that",
        "hope" to "you to that",
        "like" to "to a this",
        "love" to "you it this",
        "miss" to "you the my",
        "want" to "to a you",
        "need" to "to a help",
        "looking" to "forward for at",
        "sounds" to "good great like",
        "take" to "care a the",
        "work" to "on today tomorrow",
        "time" to "to for is",
        "the" to "same best first",
        "a" to "lot few little",
        "my" to "friend phone family",
        "your" to "help time message",
        "our" to "meeting team next",
        "to" to "the be you",
        "from" to "the home you",
        "for" to "the your me",
        "with" to "you the me",
        "and" to "I the you",
        "but" to "I it you",
        "if" to "you I we",
        "in" to "the a my",
        "at" to "the home work",
        "on" to "the my your",
        "of" to "the my course",
        "about" to "the it you",
        "not" to "sure going a",
        "so" to "much I happy",
        "very" to "much good nice",
        "no" to "problem worries thanks",
        "yes" to "I please we",
        "okay" to "thanks I see",
        "just" to "got wanted a",
        "right" to "now away here",
        "back" to "to home soon"
    ).mapValues { it.value.split(' ') }

    // Order within each initial letter is the fallback completion ranking.
    private val common = """
        and are am at as a all about any also after again away always awesome around another already able
        above accept account across act action active actually add address afternoon age ago ahead air
        airport almost alone along although amazing answer anyone anything anywhere apartment app apple
        appointment appreciate area arrive arrived ask asked available avoid awake aren't April August
        absolutely agree alright American animal anniversary appear application art assist attention aunt
        ability absence access accident according achieve activities activity addition additional admit
        adult advance advice affect afraid agency agent agreement allow amount analysis apologize apply
        approach appropriate argue arm article artist assume attack audience author authority
        automatically average accepting accepted added adjust announcement anybody anyway android
        be but back been before best because by better beautiful birthday busy big bring brother baby bad
        bag bank bathroom bed being believe black blue book both break breakfast bought boy building bus
        business buy bye baseball basketball beach bear beat became become beginning behind below beside
        between bike bill bird body boss bottle box boys bread bright button balance bar base basic
        beauty beer begin benefit besides billion bit blood board born budget built background badly
        booked booking buying battery bluetooth
        can come could call coming check can't care cool class coffee car congratulations contact cake
        called calling camera cannot change chat city clean close cold comes comfortable company complete
        computer confirm continue cooking correct cost country course crazy create currently cute
        couldn't calendar cancel carry cat catch chance children choose Christmas clear club code color
        comment community connection conversation copy couple cover current customer checking chocolate
        completed campaign campus capital card case center certain certainly challenge charge child
        choice church clearly coach college common compare consider control court culture cut cancelled
        careful cash charging cheers cinema click closed clothes cab celebration confirmed cricket
        do don't did day down done doing dinner dear different doesn't drive dad dance date daughter days
        deal decide definitely delivery design details didn't door double download dream drink driving
        during December delay describe development dog dollars drop discussed dark data dead decision
        deep despite detail determine develop difficult direction director discover disease doctor drug
        directly
        each early easy eat either else email end enjoy enough even evening ever every everyone
        everything everywhere exactly example excited excellent experience explain extra earth east
        education effect eight English entire entrance event exact excuse economic economy edge effort
        election employee energy enter environment especially establish everybody evidence executive
        exist expect expert eye emergency enjoyed expected
        for from friend friends family fine first find free food feel few fun favorite face fall fast
        father feeling feels feet file final finally finished flight follow forgot forward found Friday
        full future February fact far field fight fill film five flower forget four front funny fantastic
        feedback factor fail fear federal figure finger finish fire firm fish floor fly focus foot force
        foreign form former fund
        going good great go get got give glad game getting gone guys girl group guess green games garden
        gave gift girls goes gonna goodnight gorgeous grocery ground grow guy general glass goal goodbye
        grandparents gym gas generation government growth gun
        hello help hey have how home here happy hi hope has had his her he him hours house heart half
        hand happen happened hard having head health hear heard helpful helps high himself hold holiday
        hopefully hot hour however huge hungry husband hasn't haven't he'd he'll he's hands hang healthy
        history hospital hotel hundred happening hair heat heavy hit human
        I I'm I'll I've I'd is it it's in if into idea invite important information interested inside
        instead image include including indeed info internet interesting issue items isn't increase
        international interview invitation identify imagine impact improve indicate individual industry
        institution interest item itself
        just job join joke journey joy jump juice jealous January June July
        know keep kind kids key kitchen knowledge keyboard kidding knew knows kid kill
        love like let let's later little last long look looking life live late lunch leave language learn
        least left less letters light link list local looks lost lot loved lovely lucky lady large letter
        library listen location lots lower leaving land law lawyer lead leader level likely line lose
        loss low
        my me more morning much meet meeting make maybe most mind message minutes miss many made mail
        main man may means mean messages might minute missing moment money month months Monday mother
        movie music must myself March major making matter medical menu middle million model move machine
        magazine maintain majority manage manager market material measure media member memory mention
        method military modern missed
        not now no nice need new night next never nothing name near news number needed needs nobody
        normal notice November national nearby note nature nearly necessary network nine north
        on of or out okay only one our other over office open once old order often online option outside
        own October offer original occur off officer official oil operation opportunity organization
        others owner
        please people pretty place plan party phone put picture problem project probably parents park
        part past pay payment person photos pick play playing possible present price public push page
        paper parent pass password perfect photo plane plans point position practice prefer program
        promise provide pain participant particular particularly partner patient pattern peace perform
        performance perhaps period personal physical piece plant player police policy political poor
        popular population positive power prepare president pressure prevent private process produce
        product professional protect prove pull planning plus pizza
        quick question quite quickly quiet questions quality
        really right ready remember room read reply running real rain restaurant reading reason received
        red report request rest return ride road run recent round race radio raise range rate rather
        reach reality realize receive recently recognize record reduce reflect region relate relationship
        religious remain remove represent require research resource respond response responsibility
        result reveal rich rise risk role rule reached reminder
        so sorry see some sure she send still should say soon same something someone start school sad
        safe said Saturday save saying second seems sent service set share show side since sister sit
        sleep small social sometimes son sound sounds space special spend stand started stay stop story
        strong Sunday support sweet shouldn't she'd she'll she's September schedule search season select
        serious seven several shop shopping short sick six size song south speak student study stuff
        system suggestions scene science sea seat section seek seem sell senior sense serve shape
        significant similar simple simply sing single site situation skill smile society somebody sort
        source southern specific sport spring staff stage standard star state statement station step
        street style subject success successful such suddenly suffer suggest summer
        the to that this there thanks thank they then time today tomorrow tonight take text tell talk too
        taking talking team than that's their them thing things think thinking thought three through
        together told took top town train travel trip true try trying Tuesday turn two there's they'll
        they're they've Thursday table teacher technology ten test ticket tired twelve type typing task
        tax teach television tend term themselves theory these third those though thousand throughout
        throw toward trade traditional training treat treatment tree trial trouble truth taxi
        up us use understand until usually under update uncle university upon used using usual unit
        useful
        very visit video voice view version via visiting vacation value various vote
        we will what when where with was would want work well who why which way world were welcome wait
        waiting walk wanna wanted watch water week weekend weeks went whether while white whole wife wish
        without won't word words working works worry write writing wrong wasn't weren't wouldn't we'd
        we'll we're we've what's where's who's Wednesday wake warm weather west whatever wireless woman
        wonderful wear weight western win window within wonder worker writer
        xray xbox
        you your you're yes yesterday yet year years young yours yourself you'll you've yeah yellow you'd
        yoga
        zoom zero zone
    """.trimIndent().split(Regex("\\s+"))

    val byInitial = (common + next.values.flatten())
        .distinctBy { it.lowercase() }
        .groupBy { it.first().lowercaseChar() }
}
