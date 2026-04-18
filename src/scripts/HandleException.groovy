/**
 * HandleException.groovy
 * ─────────────────────────────────────────────────────────────────────────────
 * SAP BTP Integration Suite — P2P iFlow Exception Handler Script
 *
 * Purpose  : Captures runtime errors from the Exception Subprocess,
 *            builds a structured JSON error response, and sets the
 *            HTTP response code to 500 for return to the calling system.
 *
 * Author   : Sombarna Basu (Roll No. 2305497)
 * Course   : C_CPE — SAP Integration Suite | KIIT University
 * Version  : 1.0.0
 * Date     : April 2026
 *
 * Entry Point : handleError(Message message)
 * ─────────────────────────────────────────────────────────────────────────────
 */

import com.sap.gateway.ip.core.customdev.util.Message
import java.time.Instant

/**
 * handleError — entry point for the Exception Subprocess Groovy Script step.
 * Builds a JSON error response with structured error details.
 *
 * @param  message  SAP CPI Message object in exception state
 * @return message  Updated message with JSON error body and HTTP 500 header
 */
def Message handleError(Message message) {

    // ── Step 1: Extract error details from the exception ──────────────────
    def exception    = message.getProperty('CamelExceptionCaught')
    def errorMessage = exception?.getMessage() ?: 'Unknown error during P2P iFlow processing'
    def errorClass   = exception?.getClass()?.getSimpleName() ?: 'UnknownException'

    // ── Step 2: Retrieve tracing properties set by earlier steps ──────────
    def correlationId = message.getProperty('vendorRef')   ?: 'UNKNOWN-REF'
    def timestamp     = Instant.now().toString()

    // ── Step 3: Determine error category ──────────────────────────────────
    def errorCategory = 'PROCESSING_ERROR'
    if (errorClass.contains('XmlValidation') || errorMessage.contains('schema')) {
        errorCategory = 'SCHEMA_VALIDATION_ERROR'
    } else if (errorClass.contains('Http') || errorMessage.contains('HTTP')) {
        errorCategory = 'HTTP_CONNECTIVITY_ERROR'
    } else if (errorClass.contains('Groovy') || errorMessage.contains('NullPointer')) {
        errorCategory = 'TRANSFORMATION_ERROR'
    } else if (errorClass.contains('OData') || errorMessage.contains('OData')) {
        errorCategory = 'SAP_S4HANA_ERROR'
    }

    // ── Step 4: Build structured JSON error response ───────────────────────
    def errorResponse = """{
  "status": "ERROR",
  "errorCategory": "${errorCategory}",
  "errorMessage": "${errorMessage.replace('"', '\\"')}",
  "errorClass": "${errorClass}",
  "vendorReference": "${correlationId}",
  "timestamp": "${timestamp}",
  "system": "SAP BTP Integration Suite — P2P iFlow",
  "hint": "Check SAP Integration Suite Monitor > Message Processing Logs for full trace"
}"""

    // ── Step 5: Set error response as message body ────────────────────────
    message.setBody(errorResponse)

    // ── Step 6: Set HTTP response headers ────────────────────────────────
    message.setHeader('Content-Type', 'application/json')
    message.setHeader('CamelHttpResponseCode', '500')
    message.setProperty('errorHandled', true)

    return message
}
