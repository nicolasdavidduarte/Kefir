import com.kefir.entities.AccountingAccount
import com.kefir.entities.Customer
import com.kefir.entities.JournalEntry
import com.kefir.entities.JournalEntryLine
import com.kefir.entities.User
import com.kefir.enums.EntityName
import com.kefir.enums.JournalEntryStatus
import com.kefir.enums.JournalEntryType
import com.kefir.exceptions.DomainErrorCode
import com.kefir.exceptions.DomainException
import mothers.CustomerMother
import mothers.UserMother
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.math.BigDecimal
import java.time.OffsetDateTime
import kotlin.test.assertEquals
import kotlin.test.assertSame

class JournalEntryTest {

    private val customer: Customer = CustomerMother.sample()
    private val user: User = UserMother.sample()

    @Test
    fun postRejectsUnbalancedEntries() {
        val exception = assertThrows<DomainException> {
            post(
                listOf(
                    line(account(1), "10.0000", "0.0000"),
                    line(account(2), "0.0000", "9.0000"),
                ),
            )
        }

        assertEquals(DomainErrorCode.UNBALANCED_JOURNAL_ENTRY, exception.errorCode)
    }

    @Test
    fun postRejectsSingleLineEntries() {
        val exception = assertThrows<DomainException> {
            post(listOf(line(account(1), "10.0000", "0.0000")))
        }

        assertEquals(DomainErrorCode.INVALID_JOURNAL_ENTRY_LINES, exception.errorCode)
    }

    @Test
    fun postRejectsNonPostableAccounts() {
        val exception = assertThrows<DomainException> {
            post(
                listOf(
                    line(account(1, postingAllowed = false), "10.0000", "0.0000"),
                    line(account(2), "0.0000", "10.0000"),
                ),
            )
        }

        assertEquals(DomainErrorCode.ACCOUNTING_ACCOUNT_NOT_POSTABLE, exception.errorCode)
    }

    @Test
    fun postRejectsInactiveAccounts() {
        val exception = assertThrows<DomainException> {
            post(
                listOf(
                    line(account(1, active = false), "10.0000", "0.0000"),
                    line(account(2), "0.0000", "10.0000"),
                ),
            )
        }

        assertEquals(DomainErrorCode.ACCOUNTING_ACCOUNT_NOT_POSTABLE, exception.errorCode)
    }

    @Test
    fun postRejectsLinesWithBothDebitAndCredit() {
        val exception = assertThrows<DomainException> {
            post(
                listOf(
                    line(account(1), "5.0000", "1.0000"),
                    line(account(2), "0.0000", "4.0000"),
                ),
            )
        }

        assertEquals(DomainErrorCode.INVALID_JOURNAL_ENTRY_LINES, exception.errorCode)
    }

    @Test
    fun reverseSwapsDebitsAndCreditsAndPreventsDoubleReversal() {
        val original =
            post(
                listOf(
                    line(account(1), "10.0000", "0.0000"),
                    line(account(2), "0.0000", "10.0000"),
                ),
            )

        val reversal = original.reverse(user, "Correction")

        assertEquals(JournalEntryStatus.REVERSED, original.status)
        assertEquals(JournalEntryStatus.POSTED, reversal.status)
        assertEquals(JournalEntryType.REVERSAL.name, reversal.entryType)
        assertSame(original, reversal.reversalOfEntry)
        assertEquals(BigDecimal("0.0000"), reversal.lines[0].debitAmount)
        assertEquals(BigDecimal("10.0000"), reversal.lines[0].creditAmount)
        assertEquals(BigDecimal("10.0000"), reversal.lines[1].debitAmount)
        assertEquals(BigDecimal("0.0000"), reversal.lines[1].creditAmount)

        val exception = assertThrows<DomainException> { original.reverse(user, "Again") }
        assertEquals(DomainErrorCode.JOURNAL_ENTRY_ALREADY_REVERSED, exception.errorCode)
    }

    private fun post(lines: List<JournalEntryLine>): JournalEntry = JournalEntry.post(
        JournalEntryType.PAYMENT,
        customer,
        EntityName.LOAN,
        1L,
        "Test journal entry",
        OffsetDateTime.now(),
        user,
        lines,
    )

    private fun line(
        account: AccountingAccount,
        debit: String,
        credit: String,
    ): JournalEntryLine = JournalEntryLine.create(
        account,
        "USD",
        BigDecimal(debit),
        BigDecimal(credit),
        null,
        null,
        null,
        null,
    )

    private fun account(
        id: Int,
        active: Boolean = true,
        postingAllowed: Boolean = true,
    ): AccountingAccount {
        val account = AccountingAccount()
        setField(account, "id", id)
        setField(account, "accountCode", "10$id")
        setField(account, "name", "Test account $id")
        setField(account, "accountType", "ASSET")
        setField(account, "normalBalance", "DEBIT")
        if (active) account.activate()
        if (postingAllowed) account.enablePosting()
        return account
    }

    private fun setField(target: Any, name: String, value: Any) {
        val field = target.javaClass.getDeclaredField(name)
        field.isAccessible = true
        field.set(target, value)
    }
}
