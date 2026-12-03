package accounts.model

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.io.Serializable
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.concurrent.atomic.AtomicLong

/**
 * Persistent account entity with JPA markup. Accounts are stored in an HSQLDB
 * relational database.
 *
 * @author Paul Chapman
 */
@Entity
@Table(name = "T_ACCOUNT")
class Account : Serializable {
    @Id
    var id: Long? = null
    var number: String? = null

    @Column(name = "name")
    var owner: String? = null
    var balance: BigDecimal = BigDecimal.ZERO
        get() = field.setScale(2, RoundingMode.HALF_EVEN)
        protected set

    fun withdraw(amount: BigDecimal) {
        balance = balance.subtract(amount)
    }

    fun deposit(amount: BigDecimal) {
        balance = balance.add(amount)
    }

    override fun toString(): String = "$number [$owner]: $$balance"

    companion object {
        private val nextId: AtomicLong = AtomicLong(0L)

        fun getNextId() = nextId.addAndGet(1L)
    }
}
