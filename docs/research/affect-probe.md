# 情感-动机层 数值依据核查（Tavily 抓取）

> `answer` 是 Tavily 的 LLM 摘要，可能幻觉；`results` 是网页原文片段，以它为准。

## arousal-decay
**query**: `affective chronometry duration of emotional response arousal half-life`

**Tavily answer（需核）**: The sources indicate that the duration of emotional response arousal, or the "half-life" of affective states, varies significantly across different emotional states and measurement methods. Engaged concentration had the longest half-life at 259.7 seconds using BROMP-based detectors, but only 61.9 seconds using SR-based detectors. Frustration had a half-life of 74.3 seconds with BROMP-based detectors and 65.7 seconds with SR-based detectors. Confusion and delight had shorter half-lives of 39.9 and 44.1 seconds, respectively. These half-lives are influenced by the method of detection and the specific emotional state being measured.

- [0] The Half-Life of Epistemic Emotions: How Motivation Influences Affective Chronometry
  https://educationaldatamining.org/EDM2025/proceedings/2025.EDM.long-papers.178/index.html
  where a student still persisted in an affective state recognized one minute earlier. They proposed that this reduction in the probability of persisting in the same affective state could be effectively modeled using exponential decay and introduce the notion of affective half-life, where a half-life represents the point at which a quantity decreases to half of its initial value [7, 13]. This measure provides a more informative perspective than simply calculating the average episode length, as it identifies the point where students are equally likely to remain in or transition out of an affective state. [...] Engaged concentration showed more differences across detectors. Among our BROMP-based

- [1] The Half-Life of Epistemic Emotions: How Motivation Influences Affective Chronometry
  https://par.nsf.gov/servlets/purl/10634718
  71.9]), where it ranked in the middle among the other affective states. This value aligns more closely with the shorter half-lives (less than 30 seconds) reported by D’Mello & Graesser (2011). However, in D’Mello & Graesser’s study, the half-life of engagement (referred to by them as flow) obtained from external observers (13.6 sec.) was smaller than the half-life obtained from self-labeling (25.7 sec.). Frustration shows highly consistent results across studies. Among the BROMP-based detectors in this study, it had the third lowest decay rate, with a half-life of just over a minute (74.3 seconds, CI [69.2, 79.5]). Interestingly, the frustration decay curve for the SR-based detectors also re

- [2] Studying Affect Dynamics and Chronometry Using Sensor-Free ...
  https://educationaldatamining.org/files/conferences/EDM2018/papers/EDM2018_paper_98.pdf
  not commonly transition back and forth between states such as confusion and frustration as often as hypothesized by the theoretical model, but no other such cases emerge. 4.2 Observing Affective Chronometry The results of our aﬀective chronometry analysis illustrate the length of time students commonly spend in each aﬀec-tive state before transitioning to either another observed state or the neutral/other state. The results of this anal-ysis, depicted in Figure 3, show notable diﬀerences in aﬀec-tive half-life between aﬀective states. Engaged concentration and boredom exhibit much more gradual declines as opposed to both confusion and frustration which both exhibit steep and rapid decay. [..

- [3] http://www.manateelab.org/wp-content/uploads/Puccetti_NBBR_2021.pdf
  http://www.manateelab.org/wp-content/uploads/Puccetti_NBBR_2021.pdf
  states to states associated with emotional responding. 1.3. Affective chronometry The model of affective chronometry provides a guiding theoretical framework to characterize the temporal features of emotional responses (Davidson, 1998; Solomon and Corbit, 1974; Tomkins, 1978). The three primary parameters on which the emotional time course varies are: 1) rise-time, or the latency between stimulus onset and the initial peak of an emotional response, 2) amplitude, or the peak of an emotional response, and 3) duration, or the length of time before an emotional response returns to baseline. As has been suggested, emotional time-courses are not simple and may have multiple peaks (Verduyn et al., 

- [4] Temporal Dynamics of Affect in the Brain: Evidence from Human Imaging and Animal Models
  https://pmc.ncbi.nlm.nih.gov/articles/PMC8792368
  The model of affective chronometry provides a guiding theoretical framework to characterize the temporal features of emotional responses (Davidson, 1998; Solomon & Corbit, 1974; Tomkins, 1978). The three primary parameters on which the emotional time course varies are: 1) rise-time, or the latency between stimulus onset and the initial peak of an emotional response, 2) amplitude, or the peak of an emotional response, and 3) duration, or the length of time before an emotional response returns to baseline. As has been suggested, emotional time-courses are not simple and may have multiple peaks (Verduyn et al., 2009). Such circumstances would certainly affect the duration and may simultaneously

## arousal-physio
**query**: `how long does physiological arousal last after an emotional stimulus minutes`

**Tavily answer（需核）**: According to the sources, physiological arousal typically lasts for about 90 seconds after an emotional stimulus, as popularized by neuroanatomist Dr. Jill Bolte Taylor. However, the duration of physiological arousal can vary depending on the nature and intensity of the trigger, and it can be modulated by cognitive strategies such as cognitive reappraisal, slow exhalation breathing, mindfulness practice, and moderate aerobic exercise. Emotional arousal can also influence time perception, with emotional stimuli perceived to last longer, although the exact duration of this effect varies and can be influenced by the emotional characteristics of the stimuli.

- [0] How long does an emotion last?
  https://4cmentalhealth.com/articles/how-long-does-an-emotion-last
  It might surprise you to learn: just 90 seconds. That’s the average time it takes for an emotion to run its physiological course through the body—surge, peak, and begin to fade. This idea was popularized by neuroanatomist Dr. Jill Bolte Taylor, who explains that when a person reacts to something emotionally, there's a 90-second chemical process that occurs in the body. After that, any remaining emotional response is the result of the person choosing to stay in that emotional loop—usually by reinforcing it with thoughts, interpretations, or memories. In other words: emotions are fast. Stories are sticky. ### Emotion vs. Narrative: What Keeps You Stuck? [...] ### Emotion vs. Narrative: What Ke

- [1] Emotional Arousal: Science of Physiological and Psychological Responses
  https://neurolaunch.com/emotional-arousal
  Digestion slows. These aren’t symptoms of something going wrong. They’re your body executing a program that kept your ancestors alive. How the body responds to stimulation and stress varies considerably depending on the nature and intensity of the trigger, but the underlying architecture is shared across almost all humans. The machinery is ancient, and it’s fast. Arousal responses can fire within 200 milliseconds of encountering a threat, long before your conscious mind has formed a coherent thought about what’s happening. What makes emotional arousal genuinely interesting is that it’s not just a biological alarm. It’s also a signal that shapes cognition, memory, attention, and behavior in w

- [2] Memory Enhancement by a Semantically Unrelated Emotional Arousal Source Induced After Learning
  https://epublications.marquette.edu/cgi/viewcontent.cgi?article=1115&context=psych_fac
  Morgado-Bernal, 1997). As such, events occurring during, or even shortly after learning can alter, or modulate, the consolidation of memory. Although emotional events naturally involve arousal onset during the event itself, it typically persists also for some time afterward. Therefore, like other arousal sources, emotion can have physiological effects on memory consolidation, rather than just on encoding and attention. Indeed, although arousal can facilitate detection and encoding for long-term retention, it can also hinder retrieval for as much as 30 min (Revelle & Loftus, 1992; Walker, [...] One potential limitation of the studies by Nielson and colleagues (Nielson & Jensen, 1994; Nielson 

- [3] Physiological Arousal and Its Effects on Time Perception: A Systematic Review - Micillo - 2026 - WIREs Cognitive Science - Wiley Online Library
  https://wires.onlinelibrary.wiley.com/doi/full/10.1002/wcs.70041
  Van Hedger et al. (2017) discovered that blending emotion with a modified version of the Trier Social Stress Test (TSST—Kirschbaum et al. 1993) heightened SNS activity, indicated by Pre-Ejection Period (PEP), while diminishing PNS activity (HF-HRV). Additionally, this combination induced distortions in temporal reproduction for durations of 0.4 to 4.15 s (Figure 4A). Specifically, emotional stimuli were perceived to last longer following stress induction, emphasizing a relationship between stress and negative emotions. Interestingly, only the change in PEP was significantly correlated with time distortion for negative images, and post-TSST HR was positively correlated with time distortion fo

- [4] https://pdfs.semanticscholar.org/8bd3/eb805f94c5de9ee8476456de97cf5917d81a.pdf
  https://pdfs.semanticscholar.org/8bd3/eb805f94c5de9ee8476456de97cf5917d81a.pdf
  However, previous studies have shown inconsistent results for the impact of emotions on time perception. Some studies have found an interaction between emotion and duration (multiplication effect) in short durations of under 1 s ; however, this was not present in other time ranges . Other studies have found that the effect of emotions on time perception decreased after 2 s . In contrast, another study found that an emotion-eliciting scene can sufﬁciently increase the participants’ arousal such that time distortion not only lasts for a long time (>2 s) but also increases in intensity as the duration of the stimulus increases. Therefore, a hypothesis based on the ﬁndings of this study is that 

## mood-duration
**query**: `how long does a mood last hours days mood dynamics research`

**Tavily answer（需核）**: Moods are more diffuse than emotions, lasting hours to days, sometimes weeks, and are described as a general background state that colors interpretation of everything else. A study found sadness to be the longest-lasting emotion, with participants taking a median of 48 hours to return to baseline and fully resolving in about five days. Another study identified multiday mood cycles in individuals with depression, spanning periods of 2–34 days. Mood swings lasting beyond 72 hours without improvement, beyond one week without a clear cause, or beyond three weeks in total warrant medical evaluation.

- [0] How Long Do Emotions Last? The 90-Second Rule - ScienceInsights
  https://scienceinsights.org/how-long-do-emotions-last-the-90-second-rule
  Shame, interestingly, was one of the shortest emotions despite being intensely unpleasant. Boredom and irritation also resolved quickly. The pattern suggests that duration has less to do with how painful an emotion feels in the moment and more to do with how much ongoing mental attention you give it. ## Emotions, Moods, and Longer States Psychologists draw clear lines between emotions, moods, and personality traits based largely on how long they last. Emotions are measured in seconds to minutes. Moods are more diffuse, lasting hours to days, sometimes weeks. You might not even be able to pinpoint what caused a mood the way you can with an emotion. A mood is more like emotional weather: a gen

- [1] https://www.cs.virginia.edu/~rmw7my/papers/mood-at-scale.pdf
  https://www.cs.virginia.edu/~rmw7my/papers/mood-at-scale.pdf
  Figure 3: Hourly trends in positive affect aggregated over all users. Note the strong effect of Memorial Day weekend. the happiest time of day. We also see that most days have an affec-tive “low” mid-day with a slight improvement in the evening. We apply Fourier analysis to ﬁnd the periodicities present in both daily and hourly trends (see Fig. 4). We see strong periodicities at 12 and 24 hours, and 3, 5 and 7 days. Hourly and daily resolutions produce consistent patterns (e.g., we detect a strong 5-day period and a corresponding 120-hour period). Interestingly, a signiﬁcant fraction of power is concentrated in the hourly ﬂuctuation of mood. These ﬁndings suggest that our measure of affect i

- [2] Multiday rhythms shape mood dynamics in depression | medRxiv
  https://www.medrxiv.org/content/10.64898/2026.08.25.26361076v1.full-text
  Mood fluctuations in major depressive disorder are difficult to anticipate. The biological neural rhythms that organize mood dynamics over days to weeks remain unknown. In individuals implanted with a chronic neural sensing and stimulation device for treatment-resistant depression, we collected years-long intracranial neural recordings alongside daily mood ratings. Both mood and limbic neural activity fluctuated cyclically with multiday (multidien) periodicities of 2–34 days. An individual’s daily phase position within mood cycles tracked depression severity, distinguishing whether symptoms were rising, peaking, or resolving. Neural rhythms led mood cycles and forecast an individual’s mood t

- [3] How Long Does Mood Swings Last? | vHospital
  https://vhospital.clinic/questions/how-long-does-mood-swings-last
  The duration of mood swings is one of the most diagnostically informative features of any symptom. Acute mood swings lasting seconds to hours has different causes from subacute mood swings lasting days, or chronic mood swings persisting for weeks to months. Knowing the typical duration helps you judge whether your mood swings is following a normal course or warrants evaluation. Describe your symptoms and get a structured clinical-style output: possible causes, red flags, recommended tests, and next steps. Start Free AI Analysis → How long is too long for mood swings to last? [...] How long is too long for mood swings to last? As a general rule: mood swings that persists beyond 72 hours witho

- [4] Mood - an overview | ScienceDirect Topics
  https://www.sciencedirect.com/topics/social-sciences/mood
  Mood typically refers to a diffuse affective state that is of lower intensity than emotion, but considerably longer in duration (see Davidson, 1994). Whereas emotions are acute, moods evolve gradually over time. One can be sad or cheerful for several hours or even for several days. As opposed to emotions, moods do not involve a particular attributed object (e.g. one is not cheerful at something), but are directed at the surroundings in general, or in the words of Frijda (1986) at the ‘world as a whole’. Whereas emotions are usually elicited by an explicit cause, moods typically result from a combination of causes (e.g. bad weather, and bad coffee, and traffic jam, etc.). [...] For this revie

## dominance-dynamics
**query**: `pleasure arousal dominance PAD model temporal dynamics decay`

**Tavily answer（需核）**: The PAD model's temporal dynamics decay is criticized for its static framework that fails to address the inherent temporal dynamics of emotions, including their decay, as emotions are seen as evolving over time in response to events. The model's dominance dimension is ambiguous and criticized for overlapping with arousal, leading to measurement inconsistencies. The model's three-dimensional approach is also seen as oversimplifying the multifaceted nature of emotions. The sources indicate that while pleasure and arousal trends are somewhat predictable, dominance is very difficult to predict over long time intervals. The model lacks a universal "neutral" baseline, leading to significant variations in results across different participants.

- [0] PAD emotional state model — Grokipedia
  https://grokipedia.com/page/PAD_emotional_state_model
  emotionsemerge from ongoing interactions between bodily signals, past experiences, and environmental cues, rendering PAD's static framework philosophically limited for holistic emotional understanding. A related issue is the PAD model's portrayal of emotions as static snapshots, which fails to address their inherent temporal dynamics, including onset, escalation, decay, and transitions between states. While the model effectively maps momentary emotional positions, it does not incorporate mechanisms for tracking how pleasure, arousal, or dominance evolve over time in response to unfolding events, such as the shift from initial surprise to sustained [...] One prominent conceptual challenge to 

- [1] [PDF] Pleasure, Arousal, and Dominance Mood Traits Prediction - IAFOR
  http://iafor.org/archives/journals/iafor-journal-of-psychology-and-the-behavioral-sciences/10.22492.ijpbs.3.1.01.pdf
  were made when the trends of PAD traits in these 108 individuals were compared. The results showed that trends of each PAD components were different from one person to another. However, there were some meaningful conclusions when PAD traits were considered separately as they are independent of each other. Pleasure mood trait has various trends, but these trends are predictable. On the other hand, arousal trait is harder to predict in a short time interval, but it is easier to predict whether it would have a positive or negative sign in a long time interval because its trend has either increasing or decreasing trend in a long time interval in most of the individuals. However, dominance trait 

- [2] Socially interactive industrial robots: a PAD model of flow for emotional co-regulation
  https://pmc.ncbi.nlm.nih.gov/articles/PMC11811909
  For hypothesis 3, several mixed effect models were used to examine the relationship between PAD and Flow (for a visualization see Figure 7). Multiple regression was not useable due to the nested structure of the data. Centering did not affect the significance of the results. The mixed effect models showed no significance for any one of the predictors when used together (see Table 6). However, strong correlations between the predictors were found (Pleasure & Arousal: r = −0.59; Pleasure & Dominance: r = −0.55, Arousal & Dominance: r = 0.54). When the predictors were on their own, Dominance was a significant predictor (see Table 6). FIGURE 7 · Flow and PAD values over time for each participant

- [3] Figure 1 - from Adjusting Pleasure-Arousal-Dominance for
  https://www.academia.edu/figures/35393311/figure-1-demo-for-the-continuous-emotional-tts-pleasure
  Table 1: Objective results of emotional TTS models Table 1 reports the average results on 100 test set utterances with 95% confidence interval. For SDR/Mel-SDR, higher value shows more accurate model; whereas for SD/Mel-SD, the lower value means better performance. In teacher-forcing, sequences are temporary matched but in the free-running they are adjusted by dynamic time warping. According to the table and because the minimum change in TTS architecture is favorite, CAT-4 model is selected for demo. We presented a continuous emotional TTS capable of synthesizing speech in an unlimited number of emotions. We have adjusted the PAD values to better represent emotions in our TTS dataset. Demo w

- [4] The PAD Model: Reflections
  https://www.bwgela.com/blog/pad
  From a cognitive perspective, the PAD model illustrates how emotional responses can be mapped onto these three dimensions, allowing for a clearer understanding of how emotions influence cognition. Pleasure refers to the degree of pleasantness or unpleasantness associated with an emotional experience. Arousal indicates the intensity of the emotional response, ranging from calmness to excitement. Dominance reflects the degree of control or influence one feels in a given situation, from feelings of powerlessness to feelings of empowerment. [...] One key takeaway from the PAD model is the interdependence of these dimensions. For instance, an individual may experience high arousal and high pleasu

## core-affect-baseline
**query**: `core affect baseline set point individual differences affective chronometry`

**Tavily answer（需核）**: The sources indicate that core affect is a neurophysiologic state that blends hedonic and arousal values, and it can be depicted as a point in a two-dimensional grid. The DynAffect account proposes that each individual has an affective home base, a set point reflecting the baseline functioning of the system, which acts as a reference point for affective changes. This home base can be considered the individual's affective comfort zone. Individual differences in core affect variability are influenced by external and internal events, and these differences can change over time due to major life events or interventions. The sources also discuss affective chronometry, which refers to the temporal dynamics of an emotional response, and how individual differences in the prefrontal cortex-amygdala pathway affect the recovery time required to return to baseline following a perturbation.

- [0] https://scispace.com/pdf/feelings-change-accounting-for-individual-differences-in-the-2mofwj7exc.pdf
  https://scispace.com/pdf/feelings-change-accounting-for-individual-differences-in-the-2mofwj7exc.pdf
  Starting from the assumption that core affect can be approached as resulting from a complex, open system, the DynAffect account proposes that the affective system of each individual is character-ized by an affective home base, a set point that reflects the baseline functioning of the system. In dynamical systems terms, this home base represents the (fixed-point) attractor of the system (for more 2 KUPPENS, ORAVECZ, AND TUERLINCKX background, see, e.g., Guastello & Liebovitch, 2009; Hoeksma, Oosterlaan, Schipper, & Koot, 2007; Strogatz, 1994; Vallacher & Nowak, 2009; Vallacher et al., 2002) and can be considered to reflect the affective comfort zone of an individual, signaling that everything

- [1] The Rhythms of Recovery: Affective Chronometry and the Mechanism of Emotional Dysregulation
  https://w4dey.wordpress.com/2023/04/26/the-rhythms-of-recovery-affective-chronometry-and-the-mechanism-of-emotional-dysregulation
  This “chronometric hypothesis” provides a new, mechanistic definition of dysregulation. It is a deficit in the prefrontal cortex’s capacity to perform its role as a tonic inhibitor of the amygdala.¹⁴ This inhibitory signal is the neurobiological mechanism for recovery. It is what allows an organism to extinguish a conditioned fear response once a threat has passed, or to dampen a negative affective perturbation and return to baseline. Individual differences in the strength and efficiency of this PFC-amygdala pathway are thus a core component of affective style, dictating the chronometry (i.e., the rise time and, most critically, the recovery time) of an individual’s emotional responses.¹⁵ [.

- [2] https://sites.socsci.uci.edu/~zoravecz/bayes/data/Articles/Kuppens2010FCAFI.pdf
  https://sites.socsci.uci.edu/~zoravecz/bayes/data/Articles/Kuppens2010FCAFI.pdf
  Starting from the assumption that core affect can be approached as resulting from a complex, open system, the DynAffect account proposes that the affective system of each individual is character-ized by an affective home base, a set point that reflects the baseline functioning of the system. In dynamical systems terms, this home base represents the (fixed-point) attractor of the system (for more 2 KUPPENS, ORAVECZ, AND TUERLINCKX background, see, e.g., Guastello & Liebovitch, 2009; Hoeksma, Oosterlaan, Schipper, & Koot, 2007; Strogatz, 1994; Vallacher & Nowak, 2009; Vallacher et al., 2002) and can be considered to reflect the affective comfort zone of an individual, signaling that everything

- [3] Individual differences in core affect reactivity
  https://www.sciencedirect.com/science/article/abs/pii/S0191886909002013
  At the basis of any emotional phenomenon lies core affect, defined by Russell as “a neurophysiologic state that is consciously accessible as a simple, non-reflective feeling that is an integral blend of hedonic (pleasure–displeasure) and arousal (sleepy–activated) values” (Russell, 2003, p. 147). As such, the term core affect refers to the most elementary consciously accessible affective feelings that need not be directed at anything. At each moment in time, an individual’s core affect can be depicted as a single point in a two-dimensional grid. The hedonic dimension of this grid ranges from pleasure through a neutral point to displeasure, and represents how well one is doing; the arousal di

- [4] RUNNING HEAD: Core affect variability Individual differences in ...
  https://jbnezl.people.wm.edu/under/Core-Affect.pdf
  and activation. In this paper, we analyzed individual differences in affective variability defined as characteristics of core affect trajectories, introducing new ways to conceptualize affective variability. In two studies, participants provided repeated reports across time describing how they were feeling in terms of core affect. From these data, characteristics of participants’ core affect trajectories were derived. Across both studies, core affect variability was negatively related to average pleasantness of affect, self-esteem and agreeableness, and was positively related to neuroticism and depression. Moreover, qualitative variability, a measure of how much people experienced qualitativ

## verduyn-table
**query**: `Verduyn Lavrijsen 2014 duration of 27 emotions table sadness fear shame anger guilt`

**Tavily answer（需核）**: According to the research by Verduyn and Lavrijsen, out of 27 emotions, sadness lasted the longest, with participants reporting it took 120 hours to stop feeling sad. Fear and disgust typically lasted 30 minutes, while hatred lasted for 60 hours. Guilt lasted for 3.5 hours, stress for 3 hours, pride for 2.6 hours, being touched for 2.5 hours, and anger, boredom, and surprise for 2 hours each. Irritation and compassion each lasted for 1.3 hours, humiliation for 0.8 hours, and fear for 0.7 hours. Shame and disgust lasted for 0.5 hours each. The research also found that guilt persists much longer than shame, and anxiety lingers longer than fear.

- [0] Daily Mail | Philippe Verduyn
  https://verduynphilippe.wordpress.com/daily-mail
  And people therefore need more time to mull over and cope with what happened to fully comprehend it. To test the length and effect of emotions, Philippe Verduyn and Saskia Lavrijsen from the University of Leuven in Belgium asked 233 students to recollect recent emotional episodes and report their duration. The participants also had to answer questions about the strategies they used to cope with these emotions. Out of a set of 27 emotions, sadness lasted the longest, whereas shame, surprise, fear, disgust, boredom, being touched, irritated or feeling relief were over much faster. Typically, it took 120 hours to stop feeling sad, but just 30 minutes to get over feelings of disgust and shame. H

- [1] Emotions Are Not Created Equal: Sadness Lasts Longest, While Surprise, Fear, And Boredom End Quickly
  https://www.medicaldaily.com/emotions-are-not-created-equal-sadness-lasts-longest-while-surprise-fear-and-boredom-end-308710
  What did Verduyn and Lavrijsen discover about feelings? Out of 27 emotions, sadness lasted the longest, whereas shame, surprise, fear, disgust, boredom, irritation, relief, and feeling “touched” were often short-lived. In fact, sadness lasted up to 240 times as long as these briefer experiences. The research team also learned that, among similar emotions, duration was likely to be the differentiating factor. Guilt, for instance, persisted much longer than shame, while anxiety lingered longer than fear. [...] Another finding? Generally, the women experienced their feelings for a longer duration than did the men. Acknowledging that age may influence emotional duration, the researchers suggest 

- [2] Why Sadness Lasts 240 Times Longer Than Other Emotions
  https://www.natureworldnews.com/articles/10004/20141031/why-sadness-lasts-240-times-longer-than-other-emotions.htm
  Verduyn and Lavrijsen, along with colleagues, asked 233 high school students to recollect recent emotional episodes and report their duration. They also answered questions on how they deal with these various emotions. Out of a set of 27 emotions, sadness lasted the longest, whereas shame, surprise, fear, disgust, boredom, being touched, irritated or feeling relief came and went in a flash. What's more, just because certain emotions are similar to one another doesn't mean they last for the same amount of time. For example, the researchers realized that guilt is an emotion that persists much longer than shame, while anxiety lingers longer than fear. [...] As humans, we experience a wide range 

- [3] Sadness lasts longer than other emotions | ScienceDaily
  https://www.sciencedaily.com/releases/2014/10/141030133119.htm
  The Belgian researchers asked 233 high school students to recollect recent emotional episodes and report their duration. The participants also had to answer questions about the strategies they use to appraise and deal with these emotions. Meaningful differences in duration were indeed found to exist between emotions. Out of a set of 27 emotions, sadness lasted the longest, whereas shame, surprise, fear, disgust, boredom, being touched, irritated or feeling relief were often over in a flash. Interestingly enough, boredom also counts among the shorter emotions experienced. Verduyn and Lavrijsen say that this means that even though time seems to pass slowly when one is bored, an episode of bore

- [4] Sadness lasts longer than other emotions | EurekAlert!
  https://www.eurekalert.org/news-releases/512305
  The Belgian researchers asked 233 high school students to recollect recent emotional episodes and report their duration. The participants also had to answer questions about the strategies they use to appraise and deal with these emotions. Meaningful differences in duration were indeed found to exist between emotions. Out of a set of 27 emotions, sadness lasted the longest, whereas shame, surprise, fear, disgust, boredom, being touched, irritated or feeling relief were often over in a flash. Interestingly enough, boredom also counts among the shorter emotions experienced. Verduyn and Lavrijsen say that this means that even though time seems to pass slowly when one is bored, an episode of bore

## anger-duration
**query**: `how long does anger last minutes hours experience sampling study`

**Tavily answer（需核）**: According to the sources, anger can last around 30 minutes, but its duration varies widely. The 90-second rule, derived from Jill Bolte Taylor's memoir, is a useful guide but not a measured fact. Rumination, or replaying the event, is the main reason anger can last for hours. In one study, participants reported anger and aggression increased when venting while ruminating. The duration of anger can be influenced by the importance of the emotion-eliciting situation and the intensity of the emotion at onset, with longer durations when the eliciting stimulus reappears.

- [0] Not all emotions pass at the same speed. A study found that sadness can linger for about 120 hours, making it the longest lasting emotion compared to others like fear, boredom, or surprise that fade
  https://www.instagram.com/p/DafoexZjvIo
  Intense emotions like anger and fear sometimes lasted around 30 minutes. These responses prepare us for immediate action and may fade once

- [1] The 90-Second Rule: How Long Does Anger Really Last?
  https://sowmiyasree.com/blog/the-90-second-rule-why-your-anger-lasts-hours-and-how-to-actually-stop
  ## Key Takeaways - The 90-second rule comes from Jill Bolte Taylor's memoir; it is a useful guide, not a measured fact. - No peer-reviewed study I could find establishes a fixed 6-second or 90-second peak for anger; emotion durations vary widely. - Rumination, replaying what happened, is the main reason anger lasts for hours, and it keeps the body's stress response active. - In one study, venting while ruminating increased anger and aggression compared with doing nothing; a calm pause is a better default than rehearsing the provocation. - Slow exhales, DBT TIPP skills and reappraisal help break the replay loop. ## Conclusion [...] ### Does anger only last 90 seconds? The initial physical sur

- [2] Predicting the duration of emotional experience: two experience sampling studies.
  https://pubmed.ncbi.nlm.nih.gov/19186919
  The authors present 2 studies to explain the variability in the duration of emotional experience. Participants were asked to report the duration of their fear, anger, joy, gratitude, and sadness episodes on a daily basis. Information was further collected with regard to potential predictor variables at 3 levels: trait predictors, episode predictors, and moment predictors. Discrete-time survival analyses revealed that, for all 5 emotions under study, the higher the importance of the emotion-eliciting situation and the higher the intensity of the emotion at onset, the longer the emotional experience lasts. Moreover, a reappearance, either physically or merely mentally, of the eliciting stimulu

- [3] Predicting the Duration of Emotional Experience
  https://ppw.kuleuven.be/okp/_pdf/Verduyn2009PTDOE.pdf
  There were some further differences between the hazard func-tions of the four emotions under study. First, the hazard rates of anger and gratitude were higher at the first interval than those of joy and sadness; this means that short episodes (i.e., shorter than 10 min) for anger and gratitude more frequently occurred than for joy and sadness. Second, whereas the hazard functions of grati-tude, joy, and sadness showed a quadratic pattern, that of anger remained more or less constant during the first 50 min and dropped steeply thereafter; this indicates that emotional episodes of anger after they have survived a relatively long critical period only transform into an enduring state. This concl

- [4] The Role of Co-occurring Emotions and Personality Traits in Anger Expression
  https://pmc.ncbi.nlm.nih.gov/articles/PMC5811638
  ### Procedure The study consisted of 14 days of experiment by the experience sampling method (ESM) using iESP software. Participants were signaled 7 times per day (the time point was randomly chosen by the iESP software) during the average waking time from 8 a.m. to 8 p.m. to report their current emotions (i.e., up to 98 possible assessments per participant). There were 10,667 measurement trials across all participants, with an average of 97 measurement trials per participant. The response rate was 82.8%, which is considered to be in the normal range for an experience-sampling study (Zelenski and Larsen, 2000). ### Measures #### State-level measures [...] The main aim of the current study wa

## anxiety-duration
**query**: `how long does anxiety last hours study duration`

**Tavily answer（需核）**: According to the sources, the duration of anxiety varies significantly depending on the type of anxiety experienced. Panic attacks typically last from a few minutes to an hour, with most peaking within 5 to 20 minutes. Acute anxiety episodes triggered by specific stressors usually resolve within 30 minutes to a few hours. Generalized anxiety disorder can persist for 6 months or more without treatment, although most people feel noticeably better within 4 to 8 weeks of starting CBT or medication. Anxiety attacks do not have a set duration and can build, ease, and return. The sources do not provide a definitive answer for the exact duration of an anxiety attack.

- [0] How Long Does Anxiety Last? Timelines by Type and Treatment
  https://radiantpaththerapy.com/post/how-long-does-anxiety-last
  | | | | --- | Type of Anxiety | Typical Duration | Sign It Needs Attention | | Panic attack | 5 to 20 minutes | Attacks repeat or dread of the next one grows | | Test or situational anxiety | Hours to a few days | Worry outlasts the event | | Acute stress after trauma | 3 days to 1 month | Symptoms continue past 1 month | | Adjustment disorder | Up to 6 months after the stressor ends | Daily functioning keeps slipping | | Generalized anxiety disorder | 6 months or more | Worry fills most days | | Specific phobia | 6 months or more | Fear blocks routine activities | | Panic disorder or social anxiety disorder | Often years without treatment | Avoidance shrinks daily life | ### Panic Attack Du

- [1] What is an anxiety attack? Symptoms, duration, what to do
  https://welltory.com/blog/what-is-anxiety-attack-panic-disorders-explained
  One caution from the other side. A racing heart, or a big jump in heart rate when you stand up, is not always anxiety. It can point to heart rhythm problems or conditions like POTS (postural orthostatic tachycardia syndrome), where the trigger is physical. A fast heartbeat caused by a heart problem is often wrongly blamed on anxiety. Your body can show a pattern; a clinician is the one who can tell you what it means. ## How long do anxiety attacks last? Most panic attacks are short. By definition, they peak within minutes (doi.org). NIMH says a panic attack can last from a few minutes to an hour or sometimes longer, and that the physical symptoms usually resolve with time (NIMH). A few thing

- [2] How long does an anxiety attack usually last? | Lovon Blog
  https://lovon.app/blog/anxiety/how-long-does-an-anxiety-attack-usually-last
  ## How long does an anxiety attack usually last? An anxiety attack has no standard length. People use the phrase to describe periods of intense worry or physical tension, but it is not a formal diagnosis with a defined start, peak and end. The feeling can rise gradually, settle and then return when the same worry comes back. A panic attack is more clearly defined by a sudden surge of intense fear or discomfort that peaks within minutes. NHS guidance on panic disorder says most panic attacks last 5 to 20 minutes; some have been reported to last up to 1 hour. Those figures describe panic attacks, not every experience someone calls an anxiety attack. [...] Published: Sep 26, 2026 8 min read ## 

- [3] How Long Does Anxiety Last and What Can Help? - Doctronic
  https://www.doctronic.ai/blog/how-long-does-anxiety-last-and-what-can-help
  Acute episodes triggered by specific stressors typically resolve within 30 minutes to a few hours, while generalized anxiety disorder can persist for 6+ months without treatment. Brain chemistry variations, particularly in serotonin and GABA neurotransmitter systems, directly influence symptom duration—some people naturally recover faster than others. Cognitive behavioral therapy shows 60-80% effectiveness rates within 12-16 sessions, making it the gold standard first-line treatment for most disorders. Regular aerobic exercise for 30+ minutes releases endorphins that can reduce symptoms by 20-30%, with effects lasting 2-4 hours post-workout. [...] ### Acute Anxiety Acute anxiety typically ar

- [4] How Long Does Anxiety Last? Effective Coping Strategies
  https://www.healingpsychiatryflorida.com/anxiety/how-long-does-anxiety-last
  It’s important to remember that while these symptoms can be extremely uncomfortable, they are not dangerous and will pass. ### Duration and Frequency of Anxiety Attacks Anxiety attacks, sometimes referred to as panic attacks, are not perpetual. Typically, they span from a few minutes to half an hour, peaking around the ten-minute mark. The frequency of these attacks can vary greatly depending on the individual and the severity of their anxiety disorder, ranging from frequent to less often. [Recovery from a panic attack]( [...] ## What is the Lifespan of Anxiety? Anxiety doesn’t adhere to a uniform timeline. Its duration is subject to factors including the type of anxiety disorder, individual

## appraisal-weights
**query**: `appraisal dimensions predict valence arousal regression weights emotion`

**Tavily answer（需核）**: Appraisal dimensions predict valence and arousal regression weights emotion. The study in "Predicting Affective Choice" found that arousal plays a role in predicting choice, though its relative contribution is less than that of valence. The "Dynamic Interplay between Appraisal and Core Affect in Daily Life" used autocorrelation-crosscorrelation regression models to examine how appraisals at one point in time are associated with subsequent changes in valence or arousal. The "Emotional Dimensions: Valence, Arousal, Dominance" source highlights improvements in VAD regression via multimodal data and fusion, and the "https://edoc.ub.uni-muenchen.de/26611/1/Israel_Laura.pdf" source discusses how different weightings of appraisal dimensions affect emotion prediction.

- [0] Predicting Valence-Arousal Ratings of Words Using a Weighted Graph Method
  https://aclanthology.org/P15-2129.pdf
  the ANEW and CAW corpora. The weighted graph model achieved better perfor-mance because it predicted VA ratings by con-sidering both the relations of multiple nodes and the weights between them. For the regression-based methods, both Linear Regression and Ker-nel achieved similar results. Another observation is that the arousal prediction error is greater than that for the valence prediction, indicating that the arousal dimension is more difficult to predict. Valence ANEW (English) CAW (Chinese) RMSE MAE MAPE(%) RMSE MAE MAPE(%) Weighted Graph 1.122 0.812 11.51 1.224 0.904 13.03 PageRank 1.540 1.085 15.69 1.642 1.187 16.84 Kernel 1.926 1.385 19.55 2.028 1.426 20.57 Linear Regression 1.832 1.

- [1] Predicting Affective Choice
  https://pmc.ncbi.nlm.nih.gov/articles/PMC4153792
  The second view begins by rotating the valence and arousal dimensions by 45° (see Figure 1). The rotated dimensions, orthogonal to each other, are usually called positive affect or positive activation (PA) and negative affect or negative activation (NA; Watson & Tellegen, 1985). Some theorists suggest that increasing scores along the PA dimension represent an increasing approach motivation and increasing scores along the NA dimension represent an increasing avoid motivation (Watson, Wiese, Vaidya, & Tellegen, 1999). Because PA and NA bisect the valence-arousal axes, they receive equal contributions from valence and arousal; thus, according to this view (subsequently referred to as the equal-

- [2] The Dynamic Interplay between Appraisal and Core Affect in Daily Life
  https://pmc.ncbi.nlm.nih.gov/articles/PMC3466066
  p < 0.001 level. (A)Pleasure, (B)Activation, (C)Motivational relevance, (D)Motivational congruency, (E)Other-agency, (F)Self-agency, (G)Problem focused coping potential, (H)Emotion focused coping potential, (I)Future expectancy. Our main research question concerned how current appraisals are associated with subsequent changes in core affect and vice versa. To answer this question, we used multilevel (to take into account the nested data structure and resulting dependencies) autocorrelation-crosscorrelation regression models to examine how each of the appraisals at one point in time is associated with a subsequent change in valence or arousal, and vice versa. For instance, valence at time t w

- [3] Emotional Dimensions: Valence, Arousal, Dominance
  https://www.emergentmind.com/topics/emotional-dimensions-valence-arousal-and-dominance
  - Substantial MSE and correlation improvements in VAD regression via multimodal data and fusion (Jia et al., 2024). - Macro-F1 gains in discrete emotion classification upon adding the third dominance-like dimension to model bottlenecks (Kervadec et al., 2018). - For speech synthesis, explicit PAD conditioning yields large improvements in naturalness and the range of affective rendering (Rabiee et al., 2019, Zhou et al., 2024). Tables derived from recent work exemplify VAD scores of prototypical emotions and MWEs: | Emotion / MWE | Valence | Arousal | Dominance | ------| | anger | 3.39 | 8.10 | 8.00 | | joy | 7.36 | 7.56 | 6.49 | | sadness | 3.79 | 2.99 | 3.57 | | "over the moon" | +0.92 | +0

- [4] https://edoc.ub.uni-muenchen.de/26611/1/Israel_Laura.pdf
  https://edoc.ub.uni-muenchen.de/26611/1/Israel_Laura.pdf
  The models predict an emotion label from the set of 13 modal emotions by calculating the distance between an empirical appraisal profile, containing ratings for the 16 appraisal dimensions, and 13 emotion prototypes within a 16-dimensional appraisal space. They then return the emotion label of the prototype that shows the highest resemblance to the empirical vector. In each of the models though, we implemented a different weighting of the appraisal dimensions. As in the GENESE system, the first emotion model (M1) did not use a weighting – all appraisal dimensions were considered to be equally important in the emotion class determination. The second model (M2) and the third model (M3) include

## occ-intensity
**query**: `OCC model emotion intensity rules variables intensity`

**Tavily answer（需核）**: In the OCC model, the quantitative aspects of emotions are described in terms of potentials, thresholds, and intensities. For each of the 22 emotions, OCC provides a list of variables that affect the intensity of that emotion if its eliciting conditions hold. The idea is that the weighted sum of these variables equals the emotion’s potential. The intensity of an emotion is defined as its potential minus its threshold, or zero if the threshold is greater than the potential. The values of thresholds of emotions are not specified by OCC but are hinted to depend on global variables indicating an agent’s ‘mood.’ The model also identifies specific intensity variables such as desirability, praiseworthiness, and appealingness, as well as global variables like “sense of reality,” “proximity,” “unexpectedness,” and physiological “arousal.”

- [0] A Formal Model of Emotions: - DROPS
  https://drops.dagstuhl.de/storage/16dagstuhl-seminar-proceedings/dsp-vol08361/DagSemProc.08361.3/DagSemProc.08361.3.pdf
  In the OCC model, quantitative aspects of emotions are described in terms of potentials, thresholds, and intensities. For each of the 22 emotions, OCC provide a list of variables (e.g., desirability, praise-worthiness, effort) that affect the intensity of that emotion if its elic-iting conditions hold. The idea is that the weighted sum of these vari-ables equals the emotion’s potential. The intensity of an emotion is deﬁned as its potential minus its threshold, or zero if the threshold is greater than the potential. The values of thresholds of emotions are not speciﬁed by OCC, but they are hinted to depend on global variables indicating an agent’s ‘mood.’ For example, if an agent is in a ‘go

- [1] A Formal Model of Emotions:
  https://people.idsia.ch/~steunebrink/Publications/ECAI2008_0337.pdf
  In the OCC model, quantitative aspects of emotions are described in terms of potentials, thresholds, and intensities. For each of the 22 emotions, OCC provide a list of variables (e.g., desirability, praise-worthiness, effort) that affect the intensity of that emotion if its elic-iting conditions hold. The idea is that the weighted sum of these vari-ables equals the emotion’s potential. The intensity of an emotion is deﬁned as its potential minus its threshold, or zero if the threshold is greater than the potential. The values of thresholds of emotions are not speciﬁed by OCC, but they are hinted to depend on global variables indicating an agent’s ‘mood.’ For example, if an agent is in a ‘go

- [2] Ortony, Clore, and Collins’ (OCC) Model of Emotion - Psychology Fanatic
  https://psychologyfanatic.com/ortony-clore-and-collins-occ-model-of-emotion
  #### The Varying Strength of Emotions Finally, the OCC model accounts for why emotions vary in strength by identifying specific intensity variables. The model incorporates central variables of desirability, praiseworthiness, and appealingness. Additionally, it proposes “global variables”. These affect the intensity of all emotion types. The global variables include the “sense of reality” (how real the situation seems to the person), “proximity” (how close the situation is in time or psychological space), “unexpectedness,” and physiological “arousal.” [...] Furthermore, the model serves as a tool for understanding the “weight” or intensity of emotional experiences. By utilizing the model’s in

- [3] A Probabilistic Formalization of the Appraisal for the OCC Event ...
  https://pdfs.semanticscholar.org/446e/9c1d261624d9e32b3271a50e982b9a2bc8e1.pdf
  As aforementioned, the intensity variables explained in this chapter determine the po-tential of an emotion. An emotion will be experienced by a person only if its potential exceeds the emotion-speciﬁc threshold. The intensity of an emotion is deﬁned as the diﬀer-ence between the magnitude of its potential and the current value of the emotion threshold (Ortony et al., 1990, p. 82). The OCC authors suggest that this potential is calculated by considering the value and the weight of each variable that aﬀects emotion intensity. The value of the variable can be scaled from -1 to +1. For example, in the variable liking, -1 represents the maximum disliking, +1 the maximum liking, and 0 represents 

- [4] The OCC Model Revisited - IDSIA
  https://www.idsia.ch/~steunebrink/Publications/KI09_OCC_revisited.pdf
  Besides an example at the bottom, these speciﬁcations have three elements: (1) The type speciﬁcation provides, in a concise sentence, the conditions that elicit an emotion of the type in question. (2) A list of tokens is provided, showing which emotion words can be classiﬁed as belonging to the emotion type in question. For example, ‘fright’, ‘scared’, and ‘terriﬁed’ are all types of fear. (Of course, ‘fear’ is also a type of fear.) (3) For each emotion type, a list of variables affecting intensity is provided. These variables are local to the emotion type in question, i.e., global variables (such as arousal) that affect all emotions are not included. The idea is that higher values for these

## ema-model
**query**: `EMA process model of appraisal dynamics equations Marsella Gratch`

**Tavily answer（需核）**: The EMA process model of appraisal dynamics, developed by Stacy C. Marsella and Jonathan Gratch, posits a single and automatic appraisal process that operates over a person's interpretation of their relationship to the environment. The model argues against multiple levels of appraisal processes, instead suggesting that dynamics arise from perceptual and inferential processes operating on this interpretation. The model's current mapping from appraisal patterns to emotion labels differs from the original mapping based on the OCC model, reflecting the results of evaluation studies and incorporating controllability into appraisals of anger. EMA is designed to support multi-agent simulations, but for the human actor, the model focuses on the single-level appraisal process.

- [0] EMA: A process model of appraisal dynamics
  https://cs.uky.edu/~sgware/reading/papers/marsella2009ema.pdf
  p) = other & Controllability(self, p) – low Anger Desirability(other) < 0, causal attribution(p) = self Guilt 5 Note that Table 2 diﬀers from the original mapping described in Gratch & Marsella, 2004a; Gratch & Marsella, 2004b. The original mapping was based on the work Ortony, Clore and Collins (the OCC model). The change reﬂects the results of evaluation studies (Gratch & Marsella, 2005) and incorporates controllability into appraisals of anger. [...] We agree with Scherer’s view that appraisal checks have a typical order. However, we diﬀer from Scherer with respect to the question of whether this order is invariant and the underlying cause of the order. The position we take in EMA is that

- [1] https://lira.epac.to/DOCS-TECH/ICT%20USC%20Publications/EMA%20-%20A%20process%20model%20of%20appraisal%20dynamics.pdf
  https://lira.epac.to/DOCS-TECH/ICT%20USC%20Publications/EMA%20-%20A%20process%20model%20of%20appraisal%20dynamics.pdf
  labels. For example, an unexpected and beneficial outcome would elicit both joy and surprise. Table 2 lists EMA's current mapping from appraisal patterns to emotion labels.5 5 Note that Table 2 differs from the original mapping described in Gratch & Marsella, 2004. The original mapping was based on the work Ortony, Clore and Collins (the OCC model). The change reflects the results of evaluation studies (Gratch & Marsella, 2005) !(:"(1'%#'%!+$&"1'(+%'//!7/+2"(+'"!##%!&!/&"',"!(0$%5"6-&"1-!(0$8"(",!1+8"7%(0&"+-$"4':$/"1/'&$%"+'"Q!O!%.&)" model (1991). This mapping is not intended to be exhaustive and can be straightforwardly extended to other emotions (though this isn't a central focus of our 

- [2] https://stacymarsella.org/publications/pdf/EMA_Dynamics.pdf
  https://stacymarsella.org/publications/pdf/EMA_Dynamics.pdf
  2.3. EMA (EMotion and Adaptation) EMA is a computational model that realizes these theo-retical assumptions and requirements. Previous publica-tions provide details of the approach (see Gratch & Marsella, 2004a; Gratch & Marsella, 2004b; Marsella & Gratch, 2003 and empirical support for the validity of the model (Gratch & Marsella, 2005). Here we provide more speciﬁc details of the representational assumptions (neces-sary to describe our detailed encoding of the example situ-ation above). The description provided here also updates the details of the model. Therefore, some aspects of the model diﬀer from previously published descriptions. In par-ticular, there are diﬀerences in appraisal (e.g

- [3] EMA: A computational model of appraisal dynamics - Stacy Marsella
  https://www.stacymarsella.org/publications/pdf/N_Emcsr_Marsella.pdf
  actor looks at it. To model this, we define a S-R rule that executes the “Look” action if a sound is perceived. At time t2, EMA has perceived the flying bird. Typi-cally, EMA is attached to a simulation environment that would maintain the world state and compute the observable effects of actions such as "look." For the model, we accomplish this through a domain-specific procedure that sets "flying bird" to be true 100 ms af-ter looking at the sound. By definition in the model, "flying bird" has some negative utility for the action (U=−10). Thus, the effect of this action is appraised as undesirable and certain, leading to distress. At time t3, EMA infers the bird will attack. This fol-lows f

- [4] http://www.ccs.neu.edu/~marsella/publications/pdf/MarsellaCSR09.pdf
  http://www.ccs.neu.edu/~marsella/publications/pdf/MarsellaCSR09.pdf
  Journal of Cognitive Systems Research v10(1), 2009, pp 70-90 EMA: A process model of appraisal dynamics Stacy C. Marsella University of Southern California marsella@isi.edu Jonathan Gratch University of Southern California gratch@ict.usc.edu Abstract A computational model of emotion must explain both the rapid dynamics of some emotional reactions as well as the slower responses that follow deliberation. This is often addressed by positing multiple levels of appraisal processes such as fast pattern directed vs. slower deliberative appraisals. In our view, this confuses appraisal with inference. Rather, we argue for a single and automatic appraisal process that operates over a person’s interpr

## scherer-sec
**query**: `Scherer stimulus evaluation checks appraisal dimensions emotion differentiation`

**Tavily answer（需核）**: According to the sources, Scherer's Stimulus Evaluation Checks (SEC) model outlines a sequence of appraisal checks that determine emotion differentiation. The SEC model includes four stages: relevance check, implications check, coping potential check, and normative significance evaluation. Each stage contains specific cognitive appraisal dimensions that range from low to high scores, contributing to the emotion label and felt intensity. The relevance check evaluates personal significance, the implications check assesses consequences, the coping potential check considers the individual’s ability to manage the event, and the normative significance evaluation reflects on social or personal norms.

- [0] Profiles of Emotion-antecedent Appraisal: Testing Theoretical Predictions across Cultures
  http://www.davidmatsumoto.com/content/1997%20Profiles%20of%20Emotion%20Antecedent%20Appraisal%20Testing.pdf
  "', TABLE 1 Predictions on Emotion Differentiation based on Stimulus Evaluation Checks Joy Fear Anger Sadness Disgust Shame Guilt NoveltylExpectancy Expectedness Open Low Open Open Open Open Open Intrinsic Pleasantness Unpleasantness Low High Open Open Very high ,Open Open GoallNeed-conduciveness Goal hindrance Very low High High High Open Open LQw Coping Potential External causation Open External External Open External Internal Internal Coping ability Medium Very low High Low Open Open Open Compatibility with standards Immorality Open Qpen High Open Open Open Very high Self-consistency Open Open Low Open Qpen Very low Very low Note: This table is based on table 2 in Scherer (1986) and table

- [1] Component Process Model (CPM; Scherer, 2001) – Psychology of Human Emotion: An Open Access Textbook
  https://psu.pb.unizin.org/psych425/chapter/component-process-model-cpm
  Scherer views these SECs as the minimum appraisal people must make to distinguish their emotional experiences and to label their emotions. These SECs should be viewed as dimensional and not categorical. This means each SEC ranges from low to high scores with scores anywhere in the middle. Scherer proposes that the emotion label and felt intensity depend on the pattern of SECs that occur during the emotion. Thus, people cannot make one cognitive appraisal and determine their emotion – they must consider all their evaluations together. In the following sections, we will explain each check. Figure 2 Component Process Model (CPM) Appraisal Checks [...] The CPM divides appraisal into four differe

- [2] Conscious emotional experience emerges as a function of multilevel, appraisal-driven response synchronization
  https://www.sciencedirect.com/science/article/abs/pii/S1053810008000457
  the autonomous and somatic nervous systems (represented by downward-pointing bold arrows). In this model, emotion differentiation is predicted as the result of the net effect of all subsystem changes brought about by the outcome profile of the appraisal sequence. As shown in Fig. 1, each of the major assessment classes consists of constituent appraisal criteria, or stimulus evaluation checks (SECs). Scherer, 1984, Scherer, 2001 has proposed a componential patterning theory, which predicts specific changes in the peripheral subsystems brought about by concrete patterns of SEC results. The central assumption of the componential patterning theory is that the different organismic subsystems are 

- [3] Appraisal Models-Scherer et al — Nature-Nurture
  https://www.nature-nurture.org/appraisal-models-scherer-et-al
  Scherer replaced this model with another similar model called stimulus evaluation checks (SEC) of emotion. These checks were “presumed to underlie the emotion-constituent appraisal process” (p. 319-Sandler, Grandjean, & Scherer, 2005). SECs were initially defined as check-like or monitoring mechanisms that inspected, appraised, and evaluated (Scherer, 1984-p. 306) the environment for perceptual and environmental input important for eventually yielding expected outcome. These processes eventually gave “rise to different emotions” (Leventhal & Scherer, 1987, p.13). Scherer’s (1984) and Leventhal & Scherer’s (1987) first SEC was noted as an evaluation of novelty in response to orienting to unex

- [4] Appraisal Theories of Emotion: Primary vs Secondary
  https://yukaichou.com/behavioral-analysis/appraisal-theories-of-emotion-lazarus-scherer-primary-secondary
  Klaus Scherer pushed appraisal theory to its most detailed and most testable form with his Component Process Model. Two ideas make it distinctive. The first is that appraisal is not one judgment but a sequence of checks that run in a fixed order, each building on the last. Scherer called them stimulus evaluation checks, and grouped them into four stages. First comes a relevance check: is this novel, is it pleasant or unpleasant, does it matter to my goals? If the event clears that gate, an implication check asks what it means for my goals, who caused it, and how likely the consequences are. Then a coping potential check asks whether I can control or adjust to it, the same secondary-appraisal

## rumination-duration
**query**: `rumination prolongs emotional duration mechanism perseverative cognition`

**Tavily answer（需核）**: Rumination is characterized by a repetitive and passive form of thinking that involves dwelling on the causes, symptoms, and consequences of negative emotions or distress without engaging in active problem-solving or resolution. This process is characterized as a type of perseverative cognition centered on negative content from the past or present, which sustains emotional distress and interferes with other cognitive activities. The response styles theory holds that a ruminative response style, characterized by passive and repeated focus on distress and its causes, exacerbates and prolongs depressive symptoms. Rumination enhances mood-congruent memory and thinking, impairs problem solving, and erodes instrumental behavior and social support, setting up a self-sustaining cycle.

- [0] Rumination (psychology) — Grokipedia
  https://grokipedia.com/page/Rumination_(psychology)
  In psychology, rumination refers to a repetitive and passive form of thinking in which an individual focuses on the symptoms of their distress, as well as the possible causes and consequences of these symptoms, without engaging in active problem-solving or instrumental behaviors to alleviate the distress. This process is characterized by a perseverative, inward-oriented cognition that magnifies and prolongs negative emotional states, such as sadness or depression, rather than promoting resolution or adaptive action. The term "rumination" draws from its biological origins in ruminant animals, like cattle, which regurgitate and re-chew food in a cyclical digestive process; in human cognition, 

- [1] The daily relations of co-rumination and perseverative cognition | Scientific Reports
  https://www.nature.com/articles/s41598-025-87335-7
  As rumination prolongs the temporal extent of a stressor beyond the conventional period of reactivity22, it seems reasonable to investigate the extent to which intrapersonal and interpersonal versions of it coexist in everyday functioning. Similarly, in the case of worry, thoughts revolve around potential future events, which may or may not ever occur. Therefore, perseverative thought processes (i.e., rumination and worry) not only sustain but also actively generate stress, impacting both psychological and physiological domains23. Based on these observations, perseverative thoughts can be considered both stressors in themselves and mediators of stressor impacts24. Furthermore, previous resea

- [2] Cognitive Rumination: Brooding and Repetitive Negative Thought
  https://en.cognitivepsychology.com/Cognitive_Rumination
  ## Response Styles and the Ruminative Habit The organising theory of the field is the response styles theory, which proposes that how a person responds to the onset of depressed mood determines the mood's duration. A ruminative response, focusing attention on the distress and its implications, prolongs and intensifies the mood, whereas a distracting response, turning attention to engaging and pleasant activity, shortens it (Nolen-Hoeksema, 1991). The claim is causal and directional, and it has been tested with designs that rule out the obvious confound that unhappy people simply have more to ruminate about. [...] ## How Rumination Does Harm Rumination prolongs distress through several conver

- [3] The Weather You Bring Into the Next Room | Longevity
  https://vocal.media/longevity/the-weather-you-bring-into-the-next-room
  There's a second, quieter mechanism, more physiological than cognitive. The "perseverative cognition hypothesis," developed by Jos Brosschot and colleagues, proposes that ongoing mental representation of a stressor — worrying about it beforehand, rehearsing it after — can extend the body's stress-related physiological activation well past the point where the actual stressor has ended (Brosschot, Gerin, & Thayer, 2006). The review draws on a body of largely observational and self-report evidence linking worry and rumination to prolonged cardiovascular, endocrine, and immune activity. It's worth being precise about what this does and doesn't show: it identifies perseverative cognition as a pla

- [4] Perseverative Thinking: The Link Between Emotional Regulation and Mental Health
  https://www.mdpi.com/2673-995x/6/2/53
  The second framework, the Self-Regulatory Executive Function Model (S-REF; Wells & Matthews, 1996), focuses on what keeps emotional disorders going. According to this model, our beliefs about thinking (metacognitions) can trigger so-called Cognitive Attentional Syndrome (CAS). CAS includes perseverative thinking (like worry and rumination) and constantly scanning for threats, which become an unhelpful coping pattern in the center of CAS. Individuals may use worries and rumination in order to cope, but consequently prolong distress instead (Wells, 2010). The S-REF model views perseverative thinking as a transdiagnostic process which connects everyday emotional struggles to clinical symptoms (

## emotional-inertia
**query**: `emotional inertia autoregressive coefficient daily life Kuppens values`

**Tavily answer（需核）**: The sources indicate that emotional inertia is quantified as the autoregressive coefficient in models estimating the temporal dependency of individual emotions, reflecting how strongly emotional intensity at one time-point predicts emotional intensity at the next time-point. Higher levels of emotional inertia are associated with lower well-being. Emotional inertia is typically modeled using an autoregressive model, and it can be influenced by emotion-regulation strategies. In some cases, emotional inertia can decrease under stress, as seen in the MARS500 isolation study where participants' emotional inertia decreased as the isolation period progressed.

- [0] Emotional Inertia is Associated with Lower Well-Being when Controlling for Differences in Emotional Context
  https://pmc.ncbi.nlm.nih.gov/articles/PMC4705270
  Here, we focus on a pattern of affect dynamics labeled emotional inertia, as captured by the autocorrelation of an emotional trajectory over time. The autocorrelation of an emotion indicates how strongly emotional intensity at a given time-point predicts emotional intensity at the next time-point. Thus, higher autocorrelations (i.e., higher inertia) reflect emotions that are more self-predictable or resistant to change over time (Cook et al., 1995; Suls et al., 1998; Kuppens et al., 2010a). Given that a central function of emotions is to change in response to events and regulatory efforts (Larsen, 2000; Frijda, 2007; Kuppens et al., 2010b), higher levels of inertia may indicate that emotions

- [1] A MODEL FOR EMOTION DYNAMICS - Casper Albers
  https://casperalbers.nl/files/emotiondynamics.pdf
  135 rumination (Koval, Kuppens, Allen, & Sheeber, 2012). Emotional inertia is generally 136 MODEL FOR EMOTION DYNAMICS 7 quantified as the autoregression between successive measurements of an emotion. Note 137 that although the concept of inertia is linked to the autocorrelation, it is generally quantified 138 as a (autoregressive) regression variable. Therefore, autoregression is the adequate name 139 for this variable, although it has also been referred to as autocorrelation in literature (e.g., 140 Kuppens, Allen, & Sheeber, 2010; Kuppens & Verduyn, 2015). 141 Emotional cross-lag. Emotions can be regulated through feedback-loops: the increase 142 of one emotion may infer an increase or de

- [2] Peter Kuppens — Faculty of Psychology and Educational Sciences
  https://ppw.kuleuven.be/en/student-portal/programmes/master-of-psychology-theory-and-research/teaching-staff/00024081
  Emotions do not simply turn on and off again in an instant; rather, emotions rise and fall gradually, often persisting for a considerable period. Although it is normative for emotions to show a degree of momentum-a phenomenon known as emotional inertia-the tendency for emotions to be overly persistent has been associated with psychological maladjustment. However, the mechanisms underlying emotional inertia remain unclear. We aimed to fill this gap in the present study by investigating how the persistence of affect over time (emotional inertia) is mediated-at the within-person level-by the use of emotion-regulation strategies in daily life. We ran secondary analyses on eight experience sampli

- [3] To cite this article:
  https://dennyborsboom.com/wp-content/uploads/2017/01/bringmann2016cdta.pdf
  We applied the TV-AR model to data of two individuals who took part in a long isolation study, the MARS500 project, in which psychological and physiological data have been collected to study the effects of living in an enclosed environment for the duration of a real potential mission to Mars (i.e, 520 days; for more information see We focus here on emotional inertia, which is studied in the context of affective research. Emotional inertia is defined as the temporal dependency of individual emotions, or the self-predictability of emotions, and is typically modeled with an AR model (Kuppens et al., 2010; Suls, Green, & Hillis, 1998). However, a study by Koval and Kuppens (2012) showed that emo

- [4] Results of multilevel autoregressive models estimating associations...
  https://www.researchgate.net/figure/Results-of-multilevel-autoregressive-models-estimating-associations-between-emotional_tbl3_287215882
  Kuppens Previous studies have linked higher emotional inertia (i.e., a stronger autoregressive slope of emotions) with lower well-being.

## homeostatic-drive
**query**: `homeostatic drive accumulation satiation rate computational model agent`

**Tavily answer（需核）**: The sources describe a homeostatic drive accumulation satiation rate computational model agent within the context of homeostatic reinforcement learning (HRL). This model uses a drive function that maps from homeostatic state to motivational drive, where reductions in drive are defined as reward values. The agent learns to maximize rewards while maintaining physiological stability, and the model predicts phenomena such as satiety and risk aversion. The HRL model conceptualizes homeostasis as an RL process where minimizing deviations in internal states from an optimal level is treated as a computation for maximizing rewards. The model also predicts that the proportion of oral vs. fistula water delivery affects the speed of satiation, with higher oral portions leading to faster setpoint achievement.

- [0] Continuous Homeostatic Reinforcement Learning for Self-Regulated Autonomous Agents
  https://arxiv.org/html/2109.06580v1
  Hullian drives in reinforcement learning: There has been at least one previous attempt to incorporate the concept of Hullian drive into reinforcement learning algorithms. For example, Konidaris and Barto introduced an RL model whose reward function is a sum of Hullian drive weighted by time-dependent coefficients indicating the priority of the drive. A Hullian drive is a drive varying between 0 for total dissatisfaction and 1 for total satiation. In Konidaris and Barto, the authors put priority coefficients to give importance to hard-to-reach resources in the environment. In our model, we choose not to put a priority coefficient because it is then easier to obtain intuitions and theoretical 

- [1] Homeostasis - an overview | ScienceDirect Topics
  https://sciencedirect.com/topics/physics-and-astronomy/homeostasis
  control. We primarily focus on a branch of reinforcement learning known as homeostatic reinforcement learning (HRL). A central premise of HRL is that reward optimisation is directly coupled to homeostatic control. A central construct in this framework is the drive function which maps from homeostatic state to motivational drive, where reductions in drive are operationally defined as reward values. We explain HRL's main advantages, empirical applications, and conceptual insights. Notably, we show how simple constraints on the drive function can yield a normative account of predictive control, as well as account for phenomena such as satiety, risk aversion, and interactions between competing h

- [2] Homeostatic Reinforcement Theory Accounts for Sodium Appetitive ...
  https://hal.science/hal-04272181v1/file/nutrients-15-01015.pdf
  We further reasoned that the original 10 min two-bottle intake test used by Fortin and Roitman may not give enough time for the acutely sodium-depleted rats to reach sodium satiety (or in terms of our model—to reach the optimal settling point of its internal state that corresponds to the minimum of the drive function). In order to study rat behavior when their sodium internal state approaches and reaches the optimal balance, we simulated the two-bottle intake test over a period that was sufﬁciently long for the agent to reach the satiation state. Figure 4A shows simulations for the evolution of behavior and DA dynamics when the agents approach satiety and become replete in sodium. Figure 4A(

- [3] Homeostatic reinforcement learning for integrating reward collection and physiological stability
  https://pmc.ncbi.nlm.nih.gov/articles/PMC4270100
  Figure 9. · Simulation results of the satiation test. Left column shows results for the case where water was received only orally. Rate of responding drops rapidly (A) as the internal state approaches the setpoint (E). Also, the agent learns rapidly that upon every key pecking, it receives 1.0 unit of water (C). On the right column, upon every key-peck, 0.5 unit of water is received orally, and 0.5 unit is received via the fistula. As only oral delivery is sensed by the agent, the subjective outcome-magnitude converges to 0.5 (D). As a result, the reinforcing value of key-pecking is less than that of the oral case and thus, the rate of responding is lower (B). This in turn results in slower 

- [4] Frontiers | Heterogeneous appetite patterns in depression: computational modeling of nutritional interoception, reward processing, and decision-making
  https://www.frontiersin.org/journals/human-neuroscience/articles/10.3389/fnhum.2024.1502508/full
  ## 2 Materials and methods ### 2.1 HRL model In this study, nutritional homeostasis was modeled using the HRL model. This model assumes that homeostasis is an RL process, in which the minimization of deviations in internal states from an optimal level (i.e., homeostasis) is treated as a computation for maximizing the sum of rewards. In the HRL model, a multidimensional metric space in which each dimension represents an internal state (such as body temperature, blood glucose density, water balance, and sodium level) is defined as a “homeostatic space.” In this homeostatic space, the drive function D(Ht) is defined as the distance between the internal state of the i-th component (e.g., water o
