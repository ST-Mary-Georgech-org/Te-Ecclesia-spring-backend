package org.teEcclesia.exams.engine

class MaxFlowGraph(private val nodeCount: Int) {

    private val adjacency: Array<MutableList<FlowEdge>> = Array(nodeCount) { mutableListOf() }

    fun addEdge(fromNode: Int, toNode: Int, capacity: Int): Int {
        val forwardIndex = adjacency[fromNode].size
        val backwardIndex = adjacency[toNode].size
        adjacency[fromNode].add(
            FlowEdge(
                toNode = toNode,
                reverseEdgeIndex = backwardIndex,
                initialCapacity = capacity,
                remainingCapacity = capacity
            )
        )
        adjacency[toNode].add(
            FlowEdge(
                toNode = fromNode,
                reverseEdgeIndex = forwardIndex,
                initialCapacity = 0,
                remainingCapacity = 0
            )
        )
        return forwardIndex
    }

    fun maxFlow(source: Int, sink: Int): Long {
        var totalFlow = 0L
        val parentNodeByVertex = IntArray(nodeCount)
        val parentEdgeIndexByVertex = IntArray(nodeCount)

        while (findAugmentingPath(source, sink, parentNodeByVertex, parentEdgeIndexByVertex)) {
            val pathFlow = computeBottleneckCapacity(source, sink, parentNodeByVertex, parentEdgeIndexByVertex)
            augmentPath(source, sink, pathFlow, parentNodeByVertex, parentEdgeIndexByVertex)
            totalFlow += pathFlow.toLong()
        }

        return totalFlow
    }

    fun flowOn(fromNode: Int, edgeIndex: Int): Int {
        val edge = adjacency[fromNode][edgeIndex]
        return edge.initialCapacity - edge.remainingCapacity
    }

    private fun findAugmentingPath(
        source: Int,
        sink: Int,
        parentNodeByVertex: IntArray,
        parentEdgeIndexByVertex: IntArray
    ): Boolean {
        parentNodeByVertex.fill(-1)
        parentNodeByVertex[source] = source
        val queue = ArrayDeque<Int>()
        queue.add(source)

        while (queue.isNotEmpty() && parentNodeByVertex[sink] == -1) {
            val currentNode = queue.removeFirst()
            val outgoingEdges = adjacency[currentNode]
            for (edgeIndex in outgoingEdges.indices) {
                val edge = outgoingEdges[edgeIndex]
                if (parentNodeByVertex[edge.toNode] == -1 && edge.remainingCapacity > 0) {
                    parentNodeByVertex[edge.toNode] = currentNode
                    parentEdgeIndexByVertex[edge.toNode] = edgeIndex
                    queue.add(edge.toNode)
                }
            }
        }

        return parentNodeByVertex[sink] != -1
    }

    private fun computeBottleneckCapacity(
        source: Int,
        sink: Int,
        parentNodeByVertex: IntArray,
        parentEdgeIndexByVertex: IntArray
    ): Int {
        var bottleneck = Int.MAX_VALUE
        var currentVertex = sink
        while (currentVertex != source) {
            val previousVertex = parentNodeByVertex[currentVertex]
            val edge = adjacency[previousVertex][parentEdgeIndexByVertex[currentVertex]]
            bottleneck = minOf(bottleneck, edge.remainingCapacity)
            currentVertex = previousVertex
        }
        return bottleneck
    }

    private fun augmentPath(
        source: Int,
        sink: Int,
        pathFlow: Int,
        parentNodeByVertex: IntArray,
        parentEdgeIndexByVertex: IntArray
    ) {
        var currentVertex = sink
        while (currentVertex != source) {
            val previousVertex = parentNodeByVertex[currentVertex]
            val forwardEdge = adjacency[previousVertex][parentEdgeIndexByVertex[currentVertex]]
            forwardEdge.remainingCapacity -= pathFlow
            adjacency[currentVertex][forwardEdge.reverseEdgeIndex].remainingCapacity += pathFlow
            currentVertex = previousVertex
        }
    }
}
