/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.srm.academia.data.model.AcademiaSnapshot
import com.srm.academia.data.model.CalendarDayOrder
import com.srm.academia.data.model.ClassStatus
import com.srm.academia.data.model.MarkComponent
import com.srm.academia.data.model.SemesterTimeline
import com.srm.academia.data.model.StudentProfile
import com.srm.academia.data.model.SubjectAttendance
import com.srm.academia.data.model.SubjectMarks
import com.srm.academia.data.model.TimetableSlot
import com.srm.academia.domain.TimetableCourseResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(tableName = "student_profile")
data class StudentEntity(
    @PrimaryKey val id: Int = 1,
    val name: String,
    val registerNumber: String,
    val program: String,
    val department: String,
    val semester: String,
    val batch: String,
    val email: String,
    val gender: String,
    val dateOfBirth: String,
    val institutionName: String,
    val classSection: String,
    val facultyAdvisor: String,
    val phoneNumber: String,
    val parentName: String,
    val parentPhone: String,
    val semesterStartLabel: String,
    val lastWorkingDayLabel: String,
    val currentDayOrder: Int,
    val totalInstructionalDays: Int,
    val completedInstructionalDays: Int,
    val remainingHolidays: Int,
    val lastSyncedEpochMs: Long,
    val isSampleData: Boolean
)

@Entity(tableName = "subject_attendance")
data class AttendanceEntity(
    @PrimaryKey val courseCode: String,
    val courseTitle: String,
    val category: String,
    val faculty: String,
    val slot: String,
    val room: String,
    val conductedHours: Int,
    val absentHours: Int,
    val credits: Double
)

@Entity(tableName = "subject_marks")
data class MarksEntity(
    @PrimaryKey val courseCode: String,
    val courseTitle: String,
    val courseType: String,
    val credits: Double,
    val componentsJson: String,
    val facultyName: String = ""
)

@Entity(tableName = "timetable_slots")
data class TimetableSlotEntity(
    @PrimaryKey val id: String,
    val dayOrder: Int,
    val hourOrder: Int,
    val timeSlot: String,
    val courseCode: String,
    val courseTitle: String,
    val room: String,
    val slotCode: String,
    val statusName: String,
    val facultyName: String = ""
)

@Entity(tableName = "calendar_days")
data class CalendarDayEntity(
    @PrimaryKey val dayOfMonth: Int,
    val monthLabel: String,
    val dayOrder: Int?,
    val isHoliday: Boolean,
    val isWeekend: Boolean,
    val isToday: Boolean,
    val note: String,
    val year: Int,
    val month: Int
)

class AcademiaConverters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromMarkComponents(list: List<MarkComponent>): String = json.encodeToString(list)

    @TypeConverter
    fun toMarkComponents(raw: String): List<MarkComponent> =
        runCatching { json.decodeFromString<List<MarkComponent>>(raw) }.getOrDefault(emptyList())
}

@Dao
interface AcademiaDao {

    @Query("SELECT * FROM student_profile WHERE id = 1")
    fun observeProfile(): Flow<StudentEntity?>

    @Query("SELECT * FROM subject_attendance ORDER BY courseCode ASC")
    fun observeAttendance(): Flow<List<AttendanceEntity>>

    @Query("SELECT * FROM subject_marks ORDER BY courseCode ASC")
    fun observeMarks(): Flow<List<MarksEntity>>

    @Query("SELECT * FROM timetable_slots ORDER BY dayOrder ASC, hourOrder ASC")
    fun observeTimetable(): Flow<List<TimetableSlotEntity>>

    @Query("SELECT * FROM calendar_days ORDER BY dayOfMonth ASC")
    fun observeCalendarDays(): Flow<List<CalendarDayEntity>>

    @Query("SELECT COUNT(*) FROM student_profile")
    suspend fun profileCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: StudentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttendance(items: List<AttendanceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMarks(items: List<MarksEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTimetable(items: List<TimetableSlotEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCalendarDays(items: List<CalendarDayEntity>)

    @Query("DELETE FROM subject_attendance")
    suspend fun clearAttendance()

    @Query("DELETE FROM subject_marks")
    suspend fun clearMarks()

    @Query("DELETE FROM timetable_slots")
    suspend fun clearTimetable()

    @Query("DELETE FROM calendar_days")
    suspend fun clearCalendarDays()

    @Transaction
    suspend fun replaceSnapshot(snapshot: AcademiaSnapshot) {
        val json = Json { ignoreUnknownKeys = true }
        insertProfile(
            StudentEntity(
                id = 1,
                name = snapshot.profile.name,
                registerNumber = snapshot.profile.registerNumber,
                program = snapshot.profile.program,
                department = snapshot.profile.department,
                semester = snapshot.profile.semester,
                batch = snapshot.profile.batch,
                email = snapshot.profile.email,
                gender = snapshot.profile.gender,
                dateOfBirth = snapshot.profile.dateOfBirth,
                institutionName = snapshot.profile.institutionName,
                classSection = snapshot.profile.classSection,
                facultyAdvisor = snapshot.profile.facultyAdvisor,
                phoneNumber = snapshot.profile.phoneNumber,
                parentName = snapshot.profile.parentName,
                parentPhone = snapshot.profile.parentPhone,
                semesterStartLabel = snapshot.timeline.semesterStartLabel,
                lastWorkingDayLabel = snapshot.timeline.lastWorkingDayLabel,
                currentDayOrder = snapshot.timeline.currentDayOrder,
                totalInstructionalDays = snapshot.timeline.totalInstructionalDays,
                completedInstructionalDays = snapshot.timeline.completedInstructionalDays,
                remainingHolidays = snapshot.timeline.remainingHolidays,
                lastSyncedEpochMs = snapshot.lastSyncedEpochMs,
                isSampleData = snapshot.isSampleData
            )
        )
        clearAttendance()
        insertAttendance(
            snapshot.attendance
                .filterNot { TimetableCourseResolver.isSummaryCourse(it.courseCode, it.courseTitle) }
                .map {
                    AttendanceEntity(
                        courseCode = it.courseCode,
                        courseTitle = it.courseTitle,
                        category = it.category,
                        faculty = it.resolvedFaculty,
                        slot = it.slot,
                        room = it.room,
                        conductedHours = it.conductedHours,
                        absentHours = it.absentHours,
                        credits = it.credits
                    )
                }
        )
        clearMarks()
        insertMarks(snapshot.marks.map {
            MarksEntity(
                courseCode = it.courseCode,
                courseTitle = it.courseTitle,
                courseType = it.courseType,
                credits = it.credits,
                componentsJson = json.encodeToString(it.components),
                facultyName = it.facultyName
            )
        })
        clearTimetable()
        insertTimetable(snapshot.timetable.map {
            TimetableSlotEntity(
                id = it.id,
                dayOrder = it.dayOrder,
                hourOrder = it.hourOrder,
                timeSlot = it.timeSlot,
                courseCode = it.courseCode,
                courseTitle = it.courseTitle,
                room = it.room,
                slotCode = it.slotCode,
                statusName = it.status.name,
                facultyName = it.facultyName
            )
        })
        clearCalendarDays()
        insertCalendarDays(snapshot.calendarDays.map {
            CalendarDayEntity(
                dayOfMonth = it.dayOfMonth,
                monthLabel = it.monthLabel,
                dayOrder = it.dayOrder,
                isHoliday = it.isHoliday,
                isWeekend = it.isWeekend,
                isToday = it.isToday,
                note = it.note,
                year = it.year,
                month = it.month
            )
        })
    }

    fun observeSnapshot(): Flow<AcademiaSnapshot?> {
        val json = Json { ignoreUnknownKeys = true }
        return combine(
            observeProfile(),
            observeAttendance(),
            observeMarks(),
            observeTimetable(),
            observeCalendarDays()
        ) { profile, attendance, marks, timetable, calendar ->
            profile ?: return@combine null
            AcademiaSnapshot(
                profile = StudentProfile(
                    name = profile.name,
                    registerNumber = profile.registerNumber,
                    program = profile.program,
                    department = profile.department,
                    semester = profile.semester,
                    batch = profile.batch,
                    email = profile.email,
                    gender = profile.gender,
                    dateOfBirth = profile.dateOfBirth,
                    institutionName = profile.institutionName,
                    classSection = profile.classSection,
                    facultyAdvisor = profile.facultyAdvisor,
                    phoneNumber = profile.phoneNumber,
                    parentName = profile.parentName,
                    parentPhone = profile.parentPhone
                ),
                attendance = attendance
                    .filterNot { TimetableCourseResolver.isSummaryCourse(it.courseCode, it.courseTitle) }
                    .map {
                        SubjectAttendance(
                            courseCode = it.courseCode,
                            courseTitle = it.courseTitle,
                            category = it.category,
                            faculty = it.faculty,
                            slot = it.slot,
                            room = it.room,
                            conductedHours = it.conductedHours,
                            absentHours = it.absentHours,
                            credits = it.credits,
                            facultyName = it.faculty
                        )
                    },
                marks = marks.map {
                    SubjectMarks(
                        courseCode = it.courseCode,
                        courseTitle = it.courseTitle,
                        courseType = it.courseType,
                        credits = it.credits,
                        components = runCatching {
                            json.decodeFromString<List<MarkComponent>>(it.componentsJson)
                        }.getOrDefault(emptyList()),
                        facultyName = it.facultyName
                    )
                },
                timetable = timetable.map {
                    TimetableSlot(
                        id = it.id,
                        dayOrder = it.dayOrder,
                        hourOrder = it.hourOrder,
                        timeSlot = it.timeSlot,
                        courseCode = it.courseCode,
                        courseTitle = it.courseTitle,
                        room = it.room,
                        slotCode = it.slotCode,
                        status = runCatching { ClassStatus.valueOf(it.statusName) }
                            .getOrDefault(ClassStatus.UPCOMING),
                        facultyName = it.facultyName
                    )
                },
                calendarDays = calendar.map {
                    CalendarDayOrder(
                        dayOfMonth = it.dayOfMonth,
                        monthLabel = it.monthLabel,
                        dayOrder = it.dayOrder,
                        isHoliday = it.isHoliday,
                        isWeekend = it.isWeekend,
                        isToday = it.isToday,
                        note = it.note,
                        year = it.year,
                        month = it.month
                    )
                },
                timeline = SemesterTimeline(
                    semesterStartLabel = profile.semesterStartLabel,
                    lastWorkingDayLabel = profile.lastWorkingDayLabel,
                    currentDayOrder = profile.currentDayOrder,
                    totalInstructionalDays = profile.totalInstructionalDays,
                    completedInstructionalDays = profile.completedInstructionalDays,
                    remainingHolidays = profile.remainingHolidays
                ),
                lastSyncedEpochMs = profile.lastSyncedEpochMs,
                isSampleData = profile.isSampleData
            )
        }
    }
}

@Database(
    entities = [
        StudentEntity::class,
        AttendanceEntity::class,
        MarksEntity::class,
        TimetableSlotEntity::class,
        CalendarDayEntity::class
    ],
    version = 5,
    exportSchema = false
)
@TypeConverters(AcademiaConverters::class)
abstract class AcademiaDatabase : RoomDatabase() {
    abstract fun academiaDao(): AcademiaDao

    companion object {
        @Volatile
        private var INSTANCE: AcademiaDatabase? = null

        fun getInstance(context: Context): AcademiaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AcademiaDatabase::class.java,
                    "srm_academia_offline.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
