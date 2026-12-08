package org.teEcclesia.exams.engine

internal class FlowEdge(
    val toNode: Int,
    val reverseEdgeIndex: Int,
    val initialCapacity: Int,
    var remainingCapacity: Int
)
