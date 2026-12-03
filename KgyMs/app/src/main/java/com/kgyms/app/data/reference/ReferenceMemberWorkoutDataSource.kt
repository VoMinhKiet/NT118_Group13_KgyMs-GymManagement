package com.kgyms.app.data.reference

import com.kgyms.app.data.model.MemberWorkoutDataSource

/** Thư viện bài tập tham khảo, không kèm lịch sử tập hay PT của ai. */
internal object ReferenceMemberWorkoutDataSource : MemberWorkoutDataSource {
    override fun snapshot(now: Long) = WorkoutReferenceCatalog.snapshot()
}
