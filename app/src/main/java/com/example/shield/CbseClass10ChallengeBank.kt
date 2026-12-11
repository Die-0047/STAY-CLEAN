package com.example.shield

/**
 * Strictly covers the NCERT / CBSE Class 10 (2026-2027) rationalized syllabus.
 * Used for the Smart Study Challenge inside Focus Shield's pause overlay.
 */
data class CbseChallengeQuestion(
    val id: String,
    val subject: String, // "Maths", "Science", "SST"
    val chapter: String,
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

object CbseClass10ChallengeBank {

    val SUBJECT_FILTERS = listOf(
        "ALL" to "All CBSE 10th",
        "Maths" to "Maths",
        "Science" to "Science",
        "SST" to "Social Sci"
    )

    val questions: List<CbseChallengeQuestion> = listOf(
        // ==================== MATHEMATICS (CBSE Class 10 2026-27) ====================
        CbseChallengeQuestion(
            id = "m1",
            subject = "Maths",
            chapter = "Real Numbers",
            question = "For any two positive integers a and b, HCF(a, b) \u00D7 LCM(a, b) equals:",
            options = listOf("a + b", "a \u00D7 b", "a / b", "a\u00B2 \u00D7 b\u00B2"),
            correctIndex = 1,
            explanation = "Fundamental Theorem of Arithmetic: HCF(a,b) \u00D7 LCM(a,b) = a \u00D7 b."
        ),
        CbseChallengeQuestion(
            id = "m2",
            subject = "Maths",
            chapter = "Polynomials",
            question = "For quadratic polynomial ax\u00B2 + bx + c = 0 (a \u2260 0), the sum of zeroes (\u03B1 + \u03B2) is:",
            options = listOf("b / a", "-b / a", "c / a", "-c / a"),
            correctIndex = 1,
            explanation = "Sum of zeroes \u03B1 + \u03B2 = -b/a and product \u03B1\u03B2 = c/a."
        ),
        CbseChallengeQuestion(
            id = "m3",
            subject = "Maths",
            chapter = "Linear Equations",
            question = "A pair of linear equations has infinitely many solutions when:",
            options = listOf(
                "a\u2081/a\u2082 \u2260 b\u2081/b\u2082",
                "a\u2081/a\u2082 = b\u2081/b\u2082 \u2260 c\u2081/c\u2082",
                "a\u2081/a\u2082 = b\u2081/b\u2082 = c\u2081/c\u2082",
                "a\u2081b\u2082 = a\u2082b\u2081 only"
            ),
            correctIndex = 2,
            explanation = "Coincident lines satisfy a\u2081/a\u2082 = b\u2081/b\u2082 = c\u2081/c\u2082 (dependent & consistent)."
        ),
        CbseChallengeQuestion(
            id = "m4",
            subject = "Maths",
            chapter = "Quadratic Equations",
            question = "A quadratic equation ax\u00B2 + bx + c = 0 has two equal real roots when discriminant D is:",
            options = listOf("D > 0", "D = 0", "D < 0", "D = 1"),
            correctIndex = 1,
            explanation = "When D = b\u00B2 - 4ac = 0, both roots are real and equal to -b/(2a)."
        ),
        CbseChallengeQuestion(
            id = "m5",
            subject = "Maths",
            chapter = "Arithmetic Progressions",
            question = "The nth term of an AP with first term 'a' and common difference 'd' is:",
            options = listOf("a + nd", "a + (n - 1)d", "a - (n - 1)d", "n/2 [2a + (n-1)d]"),
            correctIndex = 1,
            explanation = "General term a\u2099 = a + (n - 1)d."
        ),
        CbseChallengeQuestion(
            id = "m6",
            subject = "Maths",
            chapter = "Triangles",
            question = "Basic Proportionality Theorem (Thales): A line drawn parallel to one side of a triangle divides the other two sides:",
            options = listOf(
                "Into equal halves always",
                "In the same ratio",
                "Perpendicularly",
                "In ratio 1 : 2"
            ),
            correctIndex = 1,
            explanation = "If DE \u2225 BC in \u25B3ABC, then AD/DB = AE/EC."
        ),
        CbseChallengeQuestion(
            id = "m7",
            subject = "Maths",
            chapter = "Coordinate Geometry",
            question = "The distance of point P(x, y) from the origin (0, 0) is:",
            options = listOf("x + y", "\u221A(x\u00B2 + y\u00B2)", "x\u00B2 + y\u00B2", "\u221A(x\u00B2 - y\u00B2)"),
            correctIndex = 1,
            explanation = "By distance formula from (0, 0): \u221A((x-0)\u00B2 + (y-0)\u00B2) = \u221A(x\u00B2 + y\u00B2)."
        ),
        CbseChallengeQuestion(
            id = "m8",
            subject = "Maths",
            chapter = "Trigonometry",
            question = "What is the exact value of sin 60\u00B0 \u00B7 cos 30\u00B0 + sin 30\u00B0 \u00B7 cos 60\u00B0?",
            options = listOf("0", "1/2", "1", "\u221A3 / 2"),
            correctIndex = 2,
            explanation = "(\u221A3/2)(\u221A3/2) + (1/2)(1/2) = 3/4 + 1/4 = 1."
        ),
        CbseChallengeQuestion(
            id = "m9",
            subject = "Maths",
            chapter = "Trigonometry",
            question = "Which trigonometric identity is always true for 0\u00B0 \u2264 \u03B8 < 90\u00B0?",
            options = listOf(
                "sec\u00B2\u03B8 - tan\u00B2\u03B8 = 1",
                "sec\u00B2\u03B8 + tan\u00B2\u03B8 = 1",
                "cosec\u00B2\u03B8 + cot\u00B2\u03B8 = 1",
                "sin\u00B2\u03B8 - cos\u00B2\u03B8 = 1"
            ),
            correctIndex = 0,
            explanation = "The three core identities: sin\u00B2+cos\u00B2=1, 1+tan\u00B2=sec\u00B2, 1+cot\u00B2=cosec\u00B2."
        ),
        CbseChallengeQuestion(
            id = "m10",
            subject = "Maths",
            chapter = "Circles",
            question = "The lengths of tangents drawn from an external point to a circle are:",
            options = listOf("Unequal", "Always equal", "Perpendicular", "Half the radius"),
            correctIndex = 1,
            explanation = "Theorem 10.2: Tangents from an external point to a circle are equal in length."
        ),
        CbseChallengeQuestion(
            id = "m11",
            subject = "Maths",
            chapter = "Areas Related to Circles",
            question = "Area of a sector of a circle with radius r and central angle \u03B8 is:",
            options = listOf(
                "(\u03B8 / 360\u00B0) \u00D7 2\u03C0r",
                "(\u03B8 / 360\u00B0) \u00D7 \u03C0r\u00B2",
                "(\u03B8 / 180\u00B0) \u00D7 \u03C0r\u00B2",
                "2\u03C0r\u00B2"
            ),
            correctIndex = 1,
            explanation = "Sector area = (\u03B8/360\u00B0) \u00D7 \u03C0r\u00B2; arc length = (\u03B8/360\u00B0) \u00D7 2\u03C0r."
        ),
        CbseChallengeQuestion(
            id = "m12",
            subject = "Maths",
            chapter = "Statistics",
            question = "The empirical relationship between Mean, Median, and Mode is:",
            options = listOf(
                "3 Median = Mode + 2 Mean",
                "3 Mean = Mode + 2 Median",
                "Mode = 3 Mean - 2 Median",
                "2 Median = Mode + 3 Mean"
            ),
            correctIndex = 0,
            explanation = "Remember: 3 Median = Mode + 2 Mean (or Mode = 3 Median - 2 Mean)."
        ),
        CbseChallengeQuestion(
            id = "m13",
            subject = "Maths",
            chapter = "Probability",
            question = "If P(E) = 0.05, what is the probability of 'not E'?",
            options = listOf("0.05", "0.95", "0.50", "1.05"),
            correctIndex = 1,
            explanation = "P(not E) = 1 - P(E) = 1 - 0.05 = 0.95."
        ),

        // ==================== SCIENCE (CBSE Class 10 2026-27) ====================
        CbseChallengeQuestion(
            id = "s1",
            subject = "Science",
            chapter = "Chemical Reactions",
            question = "Fe\u2082O\u2083 + 2Al \u2192 Al\u2082O\u2083 + 2Fe is an example of which reaction?",
            options = listOf(
                "Combination reaction",
                "Double displacement reaction",
                "Displacement (Thermit) reaction",
                "Decomposition reaction"
            ),
            correctIndex = 2,
            explanation = "More reactive Al displaces Fe from Fe\u2082O\u2083 (used to join railway tracks)."
        ),
        CbseChallengeQuestion(
            id = "s2",
            subject = "Science",
            chapter = "Acids, Bases & Salts",
            question = "What is the chemical formula of Plaster of Paris?",
            options = listOf(
                "CaSO\u2084 \u00B7 2H\u2082O",
                "CaSO\u2084 \u00B7 \u00BDH\u2082O",
                "NaHCO\u2083",
                "CaOCl\u2082"
            ),
            correctIndex = 1,
            explanation = "Heating gypsum (CaSO\u2084\u00B72H\u2082O) at 373 K forms Plaster of Paris (CaSO\u2084\u00B7\u00BDH\u2082O)."
        ),
        CbseChallengeQuestion(
            id = "s3",
            subject = "Science",
            chapter = "Metals & Non-Metals",
            question = "Which pair consists of amphoteric oxides (react with both acids and bases)?",
            options = listOf(
                "Na\u2082O and K\u2082O",
                "Al\u2082O\u2083 and ZnO",
                "CO\u2082 and SO\u2082",
                "CaO and MgO"
            ),
            correctIndex = 1,
            explanation = "Aluminium oxide (Al\u2082O\u2083) and Zinc oxide (ZnO) are classic amphoteric oxides."
        ),
        CbseChallengeQuestion(
            id = "s4",
            subject = "Science",
            chapter = "Carbon & Compounds",
            question = "What is the functional group present in butanone (CH\u2083COCH\u2082CH\u2083)?",
            options = listOf("Carboxylic acid", "Aldehyde", "Ketone", "Alcohol"),
            correctIndex = 2,
            explanation = "Suffix '-one' denotes the ketone functional group (>C=O)."
        ),
        CbseChallengeQuestion(
            id = "s5",
            subject = "Science",
            chapter = "Life Processes",
            question = "In humans, the xylem is responsible for transporting:",
            options = listOf(
                "Food in plants",
                "Water & minerals in plants",
                "Oxygen in blood",
                "Amino acids"
            ),
            correctIndex = 1,
            explanation = "Xylem transports water & minerals upward; phloem translocates food."
        ),
        CbseChallengeQuestion(
            id = "s6",
            subject = "Science",
            chapter = "Control & Coordination",
            question = "Which plant hormone promotes cell division and is rich in fruits & seeds?",
            options = listOf("Auxin", "Abscisic acid", "Cytokinin", "Adrenaline"),
            correctIndex = 2,
            explanation = "Cytokinins promote rapid cell division; Abscisic acid inhibits growth."
        ),
        CbseChallengeQuestion(
            id = "s7",
            subject = "Science",
            chapter = "Heredity",
            question = "In Mendel's monohybrid cross (Tt \u00D7 Tt), the F\u2082 phenotypic ratio is:",
            options = listOf("1 : 1", "3 : 1", "1 : 2 : 1", "9 : 3 : 3 : 1"),
            correctIndex = 1,
            explanation = "Phenotypic ratio is 3 Tall : 1 Short; Genotypic ratio is 1 TT : 2 Tt : 1 tt."
        ),
        CbseChallengeQuestion(
            id = "s8",
            subject = "Science",
            chapter = "Light",
            question = "A lens has power +2.0 D. What is its focal length and type?",
            options = listOf(
                "+50 cm, Convex lens",
                "-50 cm, Concave lens",
                "+20 cm, Convex lens",
                "-20 cm, Concave lens"
            ),
            correctIndex = 0,
            explanation = "f = 1/P = 1/2 m = +0.5 m = +50 cm; positive power means convex (converging) lens."
        ),
        CbseChallengeQuestion(
            id = "s9",
            subject = "Science",
            chapter = "Human Eye",
            question = "Myopia (near-sightedness) is corrected using a lens of suitable power that is:",
            options = listOf("Convex lens", "Concave lens", "Bifocal lens", "Plane mirror"),
            correctIndex = 1,
            explanation = "Concave lens diverges incoming light so the image shifts back onto the retina."
        ),
        CbseChallengeQuestion(
            id = "s10",
            subject = "Science",
            chapter = "Electricity",
            question = "1 kilowatt-hour (1 kWh), the commercial unit of electrical energy, equals:",
            options = listOf(
                "3.6 \u00D7 10\u2074 J",
                "3.6 \u00D7 10\u2075 J",
                "3.6 \u00D7 10\u2076 J",
                "3.6 \u00D7 10\u2077 J"
            ),
            correctIndex = 2,
            explanation = "1 kWh = 1000 W \u00D7 3600 s = 3.6 \u00D7 10\u2076 Joules."
        ),
        CbseChallengeQuestion(
            id = "s11",
            subject = "Science",
            chapter = "Magnetic Effects",
            question = "The magnetic field inside a long straight current-carrying solenoid is:",
            options = listOf(
                "Zero",
                "Uniform at all points",
                "Strongest only at the ends",
                "Always circular"
            ),
            correctIndex = 1,
            explanation = "Parallel straight field lines inside a solenoid indicate a uniform magnetic field."
        ),
        CbseChallengeQuestion(
            id = "s12",
            subject = "Science",
            chapter = "Our Environment",
            question = "According to the 10% law, if producers have 10,000 J of energy, how much reaches secondary consumers?",
            options = listOf("1,000 J", "100 J", "10 J", "500 J"),
            correctIndex = 1,
            explanation = "Producers 10,000 J \u2192 Primary consumers 1,000 J \u2192 Secondary consumers 100 J."
        ),

        // ==================== SOCIAL SCIENCE (CBSE Class 10 2026-27) ====================
        CbseChallengeQuestion(
            id = "ss1",
            subject = "SST",
            chapter = "Nationalism in Europe",
            question = "The Treaty of Vienna (1815) was hosted by which Austrian Chancellor?",
            options = listOf(
                "Otto von Bismarck",
                "Duke Metternich",
                "Giuseppe Garibaldi",
                "Count Cavour"
            ),
            correctIndex = 1,
            explanation = "Duke Metternich hosted the Congress of Vienna in 1815 to restore monarchies."
        ),
        CbseChallengeQuestion(
            id = "ss2",
            subject = "SST",
            chapter = "Nationalism in India",
            question = "The Poona Pact (September 1932) was signed between Mahatma Gandhi and:",
            options = listOf(
                "Lord Irwin",
                "Dr. B. R. Ambedkar",
                "Jawaharlal Nehru",
                "Subhas Chandra Bose"
            ),
            correctIndex = 1,
            explanation = "Poona Pact gave Depressed Classes reserved seats in provincial & central councils."
        ),
        CbseChallengeQuestion(
            id = "ss3",
            subject = "SST",
            chapter = "Power Sharing",
            question = "In Belgium, the 'Community Government' is elected by people belonging to:",
            options = listOf(
                "One economic class",
                "One language community",
                "Only Brussels residents",
                "The national parliament"
            ),
            correctIndex = 1,
            explanation = "Dutch, French, and German-speaking communities elect their own Community Government."
        ),
        CbseChallengeQuestion(
            id = "ss4",
            subject = "SST",
            chapter = "Federalism",
            question = "Which subject falls under the Concurrent List of the Indian Constitution?",
            options = listOf("Defence", "Police", "Education", "Banking"),
            correctIndex = 2,
            explanation = "Education, Forest, Trade Unions, Marriage & Adoption are in the Concurrent List."
        ),
        CbseChallengeQuestion(
            id = "ss5",
            subject = "SST",
            chapter = "Resources & Development",
            question = "Black soil (Regur soil) is ideal for growing which major crop?",
            options = listOf("Tea", "Cotton", "Jute", "Cashew nut"),
            correctIndex = 1,
            explanation = "Black soil retains moisture well and is famously known as Black Cotton Soil."
        ),
        CbseChallengeQuestion(
            id = "ss6",
            subject = "SST",
            chapter = "Sectors of Economy",
            question = "Under MGNREGA 2005, how many days of guaranteed rural wage employment per year are promised?",
            options = listOf("50 days", "100 days", "150 days", "200 days"),
            correctIndex = 1,
            explanation = "MGNREGA 2005 guarantees 100 days of employment in a year to rural households."
        )
    )

    fun pickQuestion(subjectFilter: String = "ALL", excludeId: String? = null): CbseChallengeQuestion {
        val pool = if (subjectFilter.equals("ALL", ignoreCase = true)) {
            questions
        } else {
            questions.filter { it.subject.equals(subjectFilter, ignoreCase = true) }
                .ifEmpty { questions }
        }
        val filtered = if (excludeId != null && pool.size > 1) {
            pool.filterNot { it.id == excludeId }
        } else {
            pool
        }
        return filtered.random()
    }
}
