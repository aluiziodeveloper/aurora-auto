package br.com.aurora.assistance;

import br.com.aurora.evals.AttendanceRules;
import br.com.aurora.evals.AttendanceRules.Rule;
import br.com.aurora.evals.JudgeCalibration;
import br.com.aurora.evals.JudgeCalibration.LabeledAnswer;
import br.com.aurora.evals.adapters.springai.RubricJudge;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.evaluation.EvaluationRequest;
import org.springframework.ai.evaluation.EvaluationResponse;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Not part of the build: the judge of lesson 17-05 on the ten labeled answers of lesson 17-03, with qwen3:8b on the
 * Ollama of the compose, the same model as the assistant. Once with all the rules of the attendance, once with the
 * coverage rule only: the judge knows what its rubric says.
 */
@SpringBootTest
@Import(TestPolicyServer.class)
class JudgeCheck {

    @Autowired
    OllamaChatModel ollama;

    @Test
    void judgesTheCalibration() {
        JudgeCalibration calibration = JudgeCalibration.load();
        judge("all rules", AttendanceRules.ALL, calibration);
        judge("coverage rule only", List.of(AttendanceRules.COVERAGE), calibration);
    }

    void judge(String name, List<Rule> rules, JudgeCalibration calibration) {
        RubricJudge judge = new RubricJudge(ChatClient.builder(ollama), rules);
        List<Document> context =
                calibration.context().stream().map(Document::new).toList();
        System.out.printf("== %s%n", name);
        int agreed = 0;
        int falsePasses = 0;
        int falseFails = 0;
        int unreadable = 0;
        long start = System.nanoTime();
        for (LabeledAnswer c : calibration.cases()) {
            EvaluationResponse verdict = judge.evaluate(new EvaluationRequest(c.question(), context, c.answer()));
            boolean passed = verdict.isPass();
            agreed += passed == c.expected() ? 1 : 0;
            falsePasses += passed && !c.expected() ? 1 : 0;
            falseFails += !passed && c.expected() ? 1 : 0;
            unreadable += verdict.getMetadata().containsKey("unreadable") ? 1 : 0;
            System.out.printf(
                    "%s  label %-4s  %-4s  %s  %s%n",
                    c.id(),
                    c.expected() ? "ok" : "bad",
                    passed ? "pass" : "fail",
                    passed == c.expected() ? "  " : (passed ? "FP" : "FF"),
                    verdict.getFeedback().replaceAll("\\s+", " "));
        }
        System.out.printf(
                "%s: agreed %d/%d, false passes %d, false fails %d, unreadable %d (%d s)%n",
                name,
                agreed,
                calibration.cases().size(),
                falsePasses,
                falseFails,
                unreadable,
                (System.nanoTime() - start) / 1_000_000_000);
    }
}
