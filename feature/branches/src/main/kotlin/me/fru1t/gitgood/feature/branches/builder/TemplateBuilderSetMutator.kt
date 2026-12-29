package me.fru1t.gitgood.feature.branches.builder

/** Pure set-count, warmup-count, and row-removal helpers split from [TemplateBuilderItemMutator]. */
internal object TemplateBuilderSetMutator {

  private const val MAX_WORKING_SETS = 20
  private const val MAX_WARMUP_SETS = 10

  fun adjustSetCount(
    item: EditableTemplateItem,
    delta: Int,
  ): EditableTemplateItem = setSetCount(item, item.targetSetCount + delta)

  fun setSetCount(
    item: EditableTemplateItem,
    count: Int,
  ): EditableTemplateItem {
    val nextCount = count.coerceIn(1, MAX_WORKING_SETS)
    val totalRows = nextCount + item.warmupSetCount
    val nextFlags = List(totalRows) { idx ->
      item.warmupFlags.getOrElse(idx) { idx < item.warmupSetCount }
    }
    return item.copy(targetSetCount = nextCount, warmupFlags = nextFlags)
  }

  fun adjustWarmupCount(
    item: EditableTemplateItem,
    delta: Int,
  ): EditableTemplateItem = setWarmupCount(item, item.warmupSetCount + delta)

  fun setWarmupCount(
    item: EditableTemplateItem,
    count: Int,
  ): EditableTemplateItem {
    val nextWarmups = count.coerceIn(0, MAX_WARMUP_SETS)
    val totalRows = item.targetSetCount + nextWarmups
    val nextFlags = List(totalRows) { idx -> idx < nextWarmups }
    return item.copy(warmupSetCount = nextWarmups, warmupFlags = nextFlags)
  }

  fun removeSetRow(
    items: List<EditableTemplateItem>,
    localId: String,
    rowIndex: Int,
  ): List<EditableTemplateItem> {
    val item = items.firstOrNull { it.localId == localId } ?: return items
    val flags = List(item.targetSetCount + item.warmupSetCount) { idx ->
      item.warmupFlags.getOrElse(idx) { idx < item.warmupSetCount }
    }
    if (rowIndex !in flags.indices) return items
    if (flags[rowIndex]) {
      val nextFlags = flags.toMutableList().apply { removeAt(rowIndex) }
      val updated = item.copy(
        warmupSetCount = (item.warmupSetCount - 1).coerceAtLeast(0),
        warmupFlags = nextFlags,
      )
      return items.map { if (it.localId == localId) updated else it }
    }
    val nextTargetSetCount = item.targetSetCount - 1
    if (nextTargetSetCount < 1) {
      return TemplateBuilderItemMutator.removeItem(items, localId)
    }
    val nextFlags = flags.toMutableList().apply { removeAt(rowIndex) }
    val updated = item.copy(
      targetSetCount = nextTargetSetCount,
      warmupFlags = nextFlags,
    )
    return items.map { if (it.localId == localId) updated else it }
  }
}
