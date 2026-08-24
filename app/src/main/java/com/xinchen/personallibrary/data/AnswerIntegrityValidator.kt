package com.xinchen.personallibrary.data

object AnswerIntegrityValidator {
    fun validate(answer: GroundedAnswer, validIds: Set<String>, evidenceWasProvided: Boolean): GroundedAnswer {
        require(answer.directAnswer.isNotBlank()) { "回答缺少直接结论" }
        val points = answer.keyPoints + answer.counterEvidence
        require(points.flatMap(AnswerPoint::citations).all { it.citationId in validIds }) { "回答包含不存在的引用" }
        if (evidenceWasProvided) require(answer.keyPoints.all { it.citations.isNotEmpty() }) { "关键判断缺少可核验引用" }
        return answer
    }
}
