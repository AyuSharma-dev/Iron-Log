package com.ironlog.app.data.model

import java.time.LocalDate

/**
 * One line per day, picked deterministically from the date so it stays the same
 * all day and rotates at midnight. No network, no attribution to get wrong.
 */
object Quotes {

    private val all: List<String> = listOf(
        "The set you don't want to do is the one that changes you.",
        "Discipline shows up on the days motivation sleeps in.",
        "You will never regret the session you finished.",
        "Small weights, moved often, beat big plans never started.",
        "Train for the body you want in two years, not two days.",
        "Consistency is a skill. Practise it today.",
        "The bar doesn't care how you feel. Lift it anyway.",
        "Progress hides inside boring repetition.",
        "One more rep is a decision, not a talent.",
        "Show up tired. Show up anyway.",
        "Strength is built in the reps nobody claps for.",
        "Your only competition is the log from last week.",
        "Rest is part of the programme, not a reward for it.",
        "You don't need to feel ready. You need to start.",
        "The hardest lift of the day is the door of the gym.",
        "Add a little. Repeat a lot.",
        "Sore today, stronger this month.",
        "Nobody ever regretted warming up properly.",
        "Form first. Ego never.",
        "A bad workout still beats a skipped one.",
        "The streak protects you on the days willpower doesn't.",
        "Train the body you have, not the one you wish you had.",
        "Slow reps expose weak excuses.",
        "You are one session away from a better mood.",
        "Momentum is built, never found.",
        "Log it or it didn't happen.",
        "The weight feels lighter when the habit is heavy.",
        "Effort compounds quietly, then all at once.",
        "Chase the next rep, not the next programme.",
        "Every champion was once a beginner who kept turning up.",
        "Your future self is watching this set.",
        "Fatigue is information, not a verdict.",
        "Beat yesterday. That is the whole strategy.",
        "The gym is honest. It gives back exactly what you bring.",
        "Skip the excuse, not the session.",
        "Nothing outside your control belongs in your warm-up.",
        "Strong is a habit wearing a disguise.",
        "Pick the weight that scares you slightly.",
        "Recovery is where the growth is collected.",
        "Discomfort is the toll on the road to strong.",
        "You have already done harder things than this set.",
        "Show the work. The results will follow the work.",
        "Better a short session than a perfect plan you skipped.",
        "The first ten minutes are the price of admission.",
        "Numbers on the bar go up when you stop negotiating.",
        "A five-minute warm-up saves a five-week injury.",
        "You get to do this. That is the reframe.",
        "The plan works if you do.",
        "Volume today, definition later.",
        "Turn up on the bad days and the good days take care of themselves.",
        "Train hard, eat well, sleep like it matters. It does.",
        "Nobody is coming to lift it for you. That is the good news.",
        "The last rep is where the set actually begins.",
        "Patience is a training variable.",
        "Strength is earned in increments too small to notice daily.",
        "Do not break the chain.",
        "You can be tired and still be unstoppable.",
        "Comparison steals reps. Focus returns them.",
        "The workout you dread is the one you need.",
        "Master the basics until they look effortless.",
        "There is no off-season for showing up.",
        "Choose the hard thing while it is still optional.",
        "Sweat is just your body applauding.",
        "Two sets done beats five sets imagined.",
        "The scale is one number. Your log is the whole story.",
        "Grow through what you go through, one set at a time.",
        "Push until it is interesting, then push once more.",
        "Every rep is a vote for who you are becoming.",
        "Quiet work, loud results.",
        "Start heavy on effort, light on excuses.",
        "The habit is the trophy. Everything else is a bonus.",
        "Finish the session you started."
    )

    fun forDate(date: LocalDate): String {
        val n = all.size.toLong()
        val index = (((date.toEpochDay() % n) + n) % n).toInt()
        return all[index]
    }

    /** A different line each time, used as the pep talk before a session. */
    fun random(exclude: String? = null): String =
        all.filter { it != exclude }.random()
}
