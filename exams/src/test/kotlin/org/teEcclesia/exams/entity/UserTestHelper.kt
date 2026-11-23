package org.teEcclesia.exams.entity

import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.UserRole
import java.time.LocalDate
import java.util.UUID

object UserTestHelper {
    fun adminUser(id: UUID = UUID.randomUUID()): User {
        return User(
            id = id,
            firstName = "Admin",
            secondName = "Test",
            thirdName = "User",
            lastName = "One",
            displayName = "Admin Test",
            nationalId = "12345678901234",
            phone = "+201000000001",
            passwordHash = "hash",
            birthDate = LocalDate.of(1995, 1, 1),
            buildingNo = "1",
            street = "Main",
            area = "Area",
            floor = "1",
            specialMark = "Mark",
            gender = Gender.MALE,
            role = UserRole.ADMIN
        )
    }
}
