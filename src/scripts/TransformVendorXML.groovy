/**
 * TransformVendorXML.groovy
 * ─────────────────────────────────────────────────────────────────────────────
 * SAP BTP Integration Suite — P2P iFlow Transformation Script
 *
 * Purpose  : Transforms incoming Vendor Purchase Order XML into SAP-compatible
 *            PurchaseOrder XML format for SAP S/4HANA OData API submission.
 *
 * Author   : Sombarna Basu (Roll No. 2305497)
 * Course   : C_CPE — SAP Integration Suite | KIIT University
 * Version  : 1.0.0
 * Date     : April 2026
 *
 * Entry Point : processData(Message message)
 *
 * Input  : VendorPurchaseOrder XML (via HTTP POST from vendor portal)
 * Output : PurchaseOrder XML (SAP S/4HANA OData API compatible)
 *
 * Exchange Properties Set:
 *   - processed   (Boolean) : true on successful transformation
 *   - vendorRef   (String)  : vendor's reference number for traceability
 *   - poValue     (BigDecimal): calculated PO value for routing threshold check
 *
 * ─────────────────────────────────────────────────────────────────────────────
 */

import com.sap.gateway.ip.core.customdev.util.Message
import groovy.xml.XmlSlurper
import groovy.xml.StreamingMarkupBuilder
import groovy.xml.XmlUtil

/**
 * processData — main SAP CPI entry point.
 * Called by the Groovy Script step during iFlow execution.
 *
 * @param  message  SAP CPI Message object carrying the vendor XML payload
 * @return message  Updated message object with SAP PurchaseOrder XML body
 */
def Message processData(Message message) {

    // ── Step 1: Initialise message logger ─────────────────────────────────
    def messageLog = message.getHeaders().get("SAP_MessageProcessingLogID", String.class)

    // ── Step 2: Read incoming vendor XML payload from message body ─────────
    def body   = message.getBody(String.class)
    def vendor = new XmlSlurper().parseText(body)

    // ── Step 3: Extract all required fields from vendor XML ────────────────
    def vendorId    = vendor.VendorID.text()?.trim()
    def orderDate   = vendor.OrderDate.text()?.trim()
    def refNumber   = vendor.ReferenceNumber.text()?.trim()
    def delivDate   = vendor.DeliveryDate.text()?.trim()
    def material    = vendor.Item.MaterialCode.text()?.trim()
    def description = vendor.Item.Description.text()?.trim()
    def quantity    = vendor.Item.Qty.text()?.trim()
    def plant       = vendor.Item.PlantCode.text()?.trim()
    def unitPrice   = vendor.Item.UnitPrice.text()?.trim()
    def currency    = vendor.Item.Currency.text()?.trim() ?: 'INR'

    // ── Step 4: Apply conditional business logic for SAP default fields ────
    // CompanyCode  : 1000 — KIIT Corporation legal entity
    // PurchOrg     : 1000 — Central Purchasing Organisation
    // PurchGroup   : 001  — Electronics & IT Components buying group
    // StorageLocn  : 0001 — Main warehouse at Bhubaneswar plant
    // DocumentType : NB   — Normal Bestellung (Standard Purchase Order)
    //                FO   — Framework Order (extend here for vendor type flag)
    def companyCode   = '1000'
    def purchasingOrg = '1000'
    def purchasingGrp = '001'
    def storageLocn   = '0001'
    def docType       = 'NB'

    // ── Step 5: Build SAP-compatible PurchaseOrder XML ─────────────────────
    def builder = new StreamingMarkupBuilder()
    builder.encoding = 'UTF-8'

    def sapXML = builder.bind {
        mkp.xmlDeclaration(version: '1.0', encoding: 'UTF-8')
        PurchaseOrder {
            CompanyCode(companyCode)
            DocumentType(docType)
            PurchasingOrganization(purchasingOrg)
            PurchasingGroup(purchasingGrp)
            Vendor(vendorId)
            DocumentDate(orderDate)
            DeliveryDate(delivDate)
            Item {
                Material(material)
                ShortText(description)
                Quantity(quantity)
                Plant(plant)
                StorageLocation(storageLocn)
                NetPriceAmount(unitPrice)
                DocumentCurrency(currency)
            }
        }
    }

    // ── Step 6: Set transformed XML as new message body ────────────────────
    message.setBody(XmlUtil.serialize(sapXML))

    // ── Step 7: Set exchange properties for downstream routing & tracing ───
    message.setProperty('processed', true)
    message.setProperty('vendorRef', refNumber)

    // poValue is used by the Router step for high-value PO threshold (INR 5L)
    def qty   = quantity?.toBigDecimal()  ?: BigDecimal.ZERO
    def price = unitPrice?.toBigDecimal() ?: BigDecimal.ZERO
    message.setProperty('poValue', qty * price)

    return message
}
