package dev.shelbyplus.tv;
import org.junit.Test;
import static org.junit.Assert.*;
public class QuizTest {
 @Test public void bothAgeBandsHaveThreeAnswerableQuestions(){for(int age:new int[]{3,7,8,18}){assertEquals(3,Quiz.questions(age).size());for(Quiz.Question q:Quiz.questions(age)){assertEquals(3,q.answers().length);assertTrue(q.correct()>=0&&q.correct()<3);assertFalse(q.answers()[q.correct()].isEmpty());}}}
}
