package com.aikey.keyboard.ui.keyboard

internal data class Emoji(val glyph: String, val keywords: String)
internal data class EmojiCategory(val name: String, val entries: List<Emoji>)

internal class EmojiPicker {
    var category = 0
        private set
    var searching = false
        private set
    var query = ""
        private set
    var items = EmojiCatalog.categories.first().entries
        private set

    fun select(index: Int) {
        category = index
        searching = false
        query = ""
        items = EmojiCatalog.categories[index].entries
    }

    fun toggleSearch() {
        if (searching) select(category) else searching = true
    }

    fun type(letter: Char) {
        if (!searching || query.length >= 24) return
        query += letter
        items = EmojiCatalog.search(query)
    }

    fun erase() {
        if (!searching) return
        query = query.dropLast(1)
        items = if (query.isEmpty()) EmojiCatalog.categories[category].entries else EmojiCatalog.search(query)
    }

    fun close() = select(0)
}

internal object EmojiCatalog {
    private fun category(name: String, vararg items: String) = EmojiCategory(
        name, items.map { Emoji(it.substringBefore(' '), it.substringAfter(' ')) }
    )

    val categories = listOf(
        category("Smileys",
            "😀 grin happy smile", "😂 tears joy laugh lol", "😊 blush smile happy", "😍 heart eyes love",
            "🤣 rolling laugh lol", "🥰 love hearts", "😘 kiss heart", "😉 wink", "😎 cool sunglasses",
            "🥳 party celebrate", "😄 happy smile", "😁 grin smile", "😅 sweat smile", "😆 laugh grin",
            "🙂 smile", "🙃 upside down smile", "😇 angel", "🤩 star eyes", "😋 yummy", "😜 tongue wink",
            "🤪 silly", "🤗 hug", "🤭 giggle", "🤔 thinking", "🤫 quiet", "😏 smirk", "😐 neutral",
            "🙄 eye roll", "😬 grimace", "😳 blush", "😮 surprised", "😱 scream", "😢 sad cry",
            "😭 crying sad", "🥺 please pleading", "😔 sad", "😴 sleep tired", "🤯 mind blown",
            "😡 angry mad", "🤬 angry", "😈 devil", "🤓 nerd", "🤒 sick", "😷 mask", "🤢 sick",
            "🤡 clown", "💀 skull", "👻 ghost", "💩 poop", "🤖 robot"
        ),
        category("People",
            "👋 wave hello bye", "👍 thumbs up like yes", "👎 thumbs down dislike no", "🙏 pray thanks please",
            "👏 clap applause", "🙌 celebrate hands", "👌 ok hand", "✌️ peace victory", "🤞 fingers crossed luck",
            "🤝 handshake", "💪 strong arm", "👊 fist bump", "✊ fist", "👈 left", "👉 right", "👆 up", "👇 down",
            "🖐️ hand", "✋ stop", "🤚 hand", "🤟 love", "🤘 rock", "🤙 call", "✍️ write", "👀 eyes", "👄 mouth",
            "👶 baby", "👧 girl", "👦 boy", "👩 woman", "👨 man", "👵 grandma", "👴 grandpa", "👪 family",
            "🤷 shrug", "🤦 facepalm", "🙋 hand", "💃 dance", "🕺 dance", "👑 crown"
        ),
        category("Animals",
            "🐶 dog puppy", "🐱 cat kitten", "🐭 mouse", "🐹 hamster", "🐰 bunny rabbit", "🦊 fox",
            "🐻 bear", "🐼 panda", "🐨 koala", "🐯 tiger", "🦁 lion", "🐮 cow", "🐷 pig", "🐸 frog",
            "🐵 monkey", "🙈 see no evil monkey", "🙉 hear no evil monkey", "🙊 speak no evil monkey",
            "🐔 chicken", "🐧 penguin", "🐦 bird", "🐥 chick", "🦆 duck", "🦉 owl", "🦄 unicorn",
            "🐴 horse", "🐝 bee", "🦋 butterfly", "🐢 turtle", "🐍 snake", "🐙 octopus", "🐠 fish",
            "🐬 dolphin", "🐳 whale", "🐘 elephant", "🦒 giraffe", "🐾 paw", "🌹 rose flower",
            "🌻 sunflower", "🌸 flower blossom", "🌲 tree", "🍀 luck clover", "🌿 leaf plant", "🌵 cactus"
        ),
        category("Food",
            "🍕 pizza", "🍔 burger", "🍟 fries", "🌭 hot dog", "🍿 popcorn", "🍗 chicken", "🌮 taco",
            "🥪 sandwich", "🍜 noodles", "🍝 pasta", "🍣 sushi", "🍛 curry rice", "🍚 rice", "🍞 bread",
            "🥚 egg", "🧀 cheese", "🥗 salad", "🍎 apple", "🍉 watermelon", "🍌 banana", "🍇 grapes",
            "🍓 strawberry", "🥭 mango", "🍍 pineapple", "🍊 orange", "🍋 lemon", "🍑 peach", "🥑 avocado",
            "🌶️ spicy pepper", "🎂 birthday cake", "🍰 cake", "🍩 donut", "🍪 cookie", "🍫 chocolate",
            "🍦 ice cream", "🍭 candy", "☕ coffee tea", "🍵 tea", "🥛 milk", "🍺 beer", "🥂 cheers", "🍷 wine"
        ),
        category("Activities",
            "⚽ football soccer", "🏀 basketball", "🏈 football", "⚾ baseball", "🎾 tennis", "🏐 volleyball",
            "🏏 cricket", "🏸 badminton", "🏓 ping pong", "🎱 pool", "🥊 boxing", "⛳ golf", "🚴 cycling",
            "🏊 swimming", "🏃 running", "🏆 trophy win", "🥇 gold medal", "🥈 silver medal", "🥉 bronze medal",
            "🎉 party celebrate congratulations", "🎊 confetti party", "🎈 balloon birthday", "🎁 present gift",
            "🎮 game controller", "🎯 target", "🎲 dice", "🎨 art paint", "🎤 microphone sing", "🎧 headphones music",
            "🎸 guitar", "🎹 piano", "🎵 music note", "🎶 music notes", "🎬 movie", "🎭 theater", "🎪 circus"
        ),
        category("Travel",
            "🚗 car", "🚕 taxi cab", "🚌 bus", "🚑 ambulance", "🚓 police", "🚚 truck", "🚲 bike bicycle",
            "🛵 scooter", "🏍️ motorcycle", "🚂 train", "🚆 train", "🚇 metro", "✈️ plane flight airplane",
            "🚀 rocket", "🚁 helicopter", "⛵ boat", "🚢 ship", "🏠 house home", "🏢 office", "🏫 school",
            "🏥 hospital", "🏨 hotel", "🏖️ beach", "🏝️ island", "⛰️ mountain", "🏕️ camping", "🌇 sunset",
            "🌍 earth world", "🌎 globe", "🗺️ map", "🌈 rainbow", "☀️ sun sunny", "🌙 moon night", "⭐ star",
            "🌧️ rain", "☁️ cloud", "❄️ snow", "⚡ lightning", "🌊 wave water", "🌴 palm tree"
        ),
        category("Objects",
            "💡 idea light bulb", "📱 phone mobile", "💻 computer laptop", "⌨️ keyboard", "🖥️ desktop",
            "📷 camera photo", "📺 tv", "⌚ watch", "⏰ alarm clock", "🔋 battery", "🔌 plug", "📞 call telephone",
            "🔔 bell notification", "📧 email", "✉️ letter mail", "📅 calendar date", "📌 pin", "📍 location pin",
            "📎 clip", "📝 memo note", "✏️ pencil", "📚 books", "📖 read book", "💰 money bag", "💵 cash money",
            "💳 card", "💎 diamond", "💍 ring", "🔑 key", "🔒 lock", "🔓 unlock", "🔎 search", "🛠️ tools",
            "🔨 hammer", "💊 medicine pill", "🛒 cart shopping", "👕 shirt", "👟 shoe", "🎒 bag", "☂️ umbrella"
        ),
        category("Symbols",
            "❤️ red heart love", "🧡 orange heart", "💛 yellow heart", "💚 green heart", "💙 blue heart",
            "💜 purple heart", "🖤 black heart", "🤍 white heart", "💔 broken heart", "💕 hearts love",
            "💖 sparkle heart", "💯 hundred", "🔥 fire hot", "✨ sparkle stars", "💫 dizzy star", "💥 boom",
            "💤 sleep", "💬 chat message", "✅ check yes done", "❌ cross no", "✔️ tick check", "❗ exclamation",
            "❓ question", "⚠️ warning", "⛔ stop", "🚫 prohibited", "♻️ recycle", "➕ plus", "➖ minus",
            "⬆️ up arrow", "⬇️ down arrow", "⬅️ left arrow", "➡️ right arrow", "🔴 red circle", "🔵 blue circle",
            "⚫ black circle", "⚪ white circle", "🔶 orange diamond", "🔷 blue diamond", "♾️ infinity"
        )
    )

    private val all = categories.flatMap { it.entries }

    fun search(keyword: String): List<Emoji> {
        if (keyword.isBlank()) return all
        val query = keyword.lowercase().trim()
        return categories.firstOrNull { it.name.startsWith(query, ignoreCase = true) && query.length >= 3 }
            ?.entries ?: all.filter { query in it.keywords || query in it.keywords.replace(" ", "") }
    }
}
