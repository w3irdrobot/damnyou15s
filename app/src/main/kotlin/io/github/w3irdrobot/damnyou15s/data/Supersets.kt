package io.github.w3irdrobot.damnyou15s.data

/**
 * The supersets among a workout's movements (D-037), given each movement's
 * `supersetGroup` in position order. A superset is a run of two or more
 * neighbors sharing a non-null group; each comes back as the range of its
 * members' indices. A group number that no neighbor shares makes no
 * superset, so nothing needs tidying when one shrinks to a single member.
 */
fun supersets(groups: List<Int?>): List<IntRange> {
    val runs = mutableListOf<IntRange>()
    var start = 0
    while (start < groups.size) {
        val group = groups[start]
        var end = start
        while (end + 1 < groups.size && groups[end + 1] == group) {
            end++
        }
        val isSuperset = group != null && end > start
        if (isSuperset) {
            runs += start..end
        }
        start = end + 1
    }
    return runs
}
