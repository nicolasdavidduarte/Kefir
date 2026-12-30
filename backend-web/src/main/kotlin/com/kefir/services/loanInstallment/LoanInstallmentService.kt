package com.kefir.services.loanInstallment

import com.kefir.config.security.AuthService
import com.kefir.entities.Loan
import com.kefir.entities.LoanInstallment
import com.kefir.entities.User
import com.kefir.enums.AmortizationTypeName
import com.kefir.enums.LoanInstallmentStatus
import com.kefir.enums.LoanStatus
import com.kefir.enums.PaymentMethodName
import com.kefir.exceptions.ApiException
import com.kefir.exceptions.ErrorCode
import com.kefir.ledger.JournalEntryService
import com.kefir.persistence.repositories.LoanInstallmentRepository
import com.kefir.persistence.repositories.LoanRepository
import com.kefir.services.account.AccountCommandService
import com.kefir.services.loanInstallment.payment.LoanInstallmentPaymentService
import com.kefir.services.loanInstallment.payment.PaymentMethodService
import com.kefir.services.user.UserService
import com.kefir.web.dtos.loanInstallment.InstallmentData
import com.kefir.web.dtos.loanInstallmentPayment.LoanInstallmentResponse
import com.kefir.web.dtos.loanInstallmentPayment.toResponse
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime

@Service
class LoanInstallmentService(
    private val loanRepository: LoanRepository,
    private val loanInstallmentRepository: LoanInstallmentRepository,
    private val paymentMethodService: PaymentMethodService,
    private val loanInstallmentPaymentService: LoanInstallmentPaymentService,
    private val accountCommandService: AccountCommandService,
    private val userService: UserService,
    private val authService: AuthService,
    private val journalEntryService: JournalEntryService,
    calculatorsList: List<AmortizationCalculator>,
) {

    private val calculators: Map<AmortizationTypeName, AmortizationCalculator> =
        calculatorsList.associateBy { it.type }

    @Transactional(readOnly = true)
    fun getAllInstallments(loanId: Long): List<LoanInstallmentResponse> {
        val loanInstallments = loanInstallmentRepository.findAllByLoanIdOrderByNumberAsc(loanId).map(LoanInstallment::toResponse)

        if (loanInstallments.isEmpty()) {
            throw ApiException(ErrorCode.LOAN_INSTALLMENTS_NOT_FOUND)
        }

        return loanInstallments
    }

    @Transactional
    fun createPayment(loanId: Long, installmentNumber: Int, paymentMethod: PaymentMethodName): LoanInstallmentResponse {
        val account = accountCommandService.getByLoanIdForUpdate(loanId)
        if (!account.isActive()) throw ApiException(ErrorCode.ACCOUNT_NOT_VALID)

        val loan = loanRepository.findByIdForUpdate(loanId).orElseThrow { throw ApiException(ErrorCode.LOAN_NOT_FOUND) }

        val paymentSchedule = loanInstallmentRepository.findAllByLoanIdOrderByNumberAsc(loanId)

        val currentInstallment = paymentSchedule[installmentNumber - 1]

        val previousInstallment: LoanInstallment? = if (installmentNumber > 1) {
            paymentSchedule[installmentNumber - 2]
        } else {
            null
        }

        val paymentMethod = paymentMethodService.getByName(paymentMethod.name)

        paymentValidations(currentInstallment, previousInstallment)

        val user = userService.getById(authService.currentUserId)
        val now = OffsetDateTime.now()

        currentInstallment.status = LoanInstallmentStatus.PAID
        currentInstallment.updatedAt = now
        currentInstallment.updatedBy = user

        loanInstallmentPaymentService.create(currentInstallment, paymentMethod)

        account.subtractBalance(currentInstallment.totalAmount, user)

        loan.updateRemainingBalance(user, currentInstallment.principalAmount)

        if (
            currentInstallment.principalAmount.signum() != 0 ||
                currentInstallment.totalAmount.signum() != 0
        ) {
            journalEntryService.reconcileAccruedInterestForPayment(loan, currentInstallment, user)
            journalEntryService.recordInstallmentPayment(loan, currentInstallment, user)
        }

        if (currentInstallment.number == paymentSchedule.last().number) {
            loan.updateRemainingBalanceAfterLastInstallmentPayment(user)
            journalEntryService.reconcileFinalPrincipalSettlement(loan, user)
            loan.close(user)
        }

        return currentInstallment.toResponse()
    }

    fun paymentValidations(loanInstallment: LoanInstallment, previousInstallment: LoanInstallment?) {
        if (loanInstallment.loan.status != LoanStatus.ACTIVE) {
            throw ApiException(ErrorCode.LOAN_NOT_VALID)
        }

        if (loanInstallment.status != LoanInstallmentStatus.PAYMENT_PENDING && loanInstallment.status != LoanInstallmentStatus.OVERDUE) {
            throw ApiException(ErrorCode.LOAN_INSTALLMENT_NOT_VALID_FOR_PAYMENT)
        }

        if (previousInstallment != null) {
            if (previousInstallment.status != LoanInstallmentStatus.PAID) {
                throw ApiException(ErrorCode.LOAN_INSTALLMENT_PENDING)
            }
        }
    }

    @Transactional
    fun createInstallmentsSchedule(loan: Loan): List<LoanInstallment> {
        val calculator = calculators[loan.amortizationType.name]
            ?: throw IllegalArgumentException("Unsupported amortization type: ${loan.amortizationType.name}")

        val schedule = calculator.generateSchedule(
            loan.monthlyInterestRate,
            loan.principalAmount,
            loan.numberOfInstallments,
        )

        val loanInstallments = schedule.map { it.toEntity(loan) }

        return loanInstallmentRepository.saveAll(loanInstallments)
    }

    fun updateInstallmentsForChargeOff(loanId: Long, user: User) {
        val installments = loanInstallmentRepository.findByLoanIdForChargeOff(loanId)

        installments.forEach {
            it.status = LoanInstallmentStatus.CHARGE_OFF
            it.updatedAt = OffsetDateTime.now()
            it.updatedBy = user
        }
    }

    private fun InstallmentData.toEntity(loan: Loan): LoanInstallment = LoanInstallment.createNew(
        loan = loan,
        number = this.number,
        principalAmount = this.principalAmount,
        interestAmount = this.interestAmount,
        totalAmount = this.totalAmount,
        remainingBalance = this.remainingBalance,
        paymentDueDate = loan.openingDate.plusMonths(this.number.toLong()),
        createdBy = loan.createdBy,
    )
}
