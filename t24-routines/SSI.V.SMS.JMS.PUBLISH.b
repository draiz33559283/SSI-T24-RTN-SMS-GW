*-----------------------------------------------------------------------------
* <Rating>-10</Rating>
*-----------------------------------------------------------------------------
* AUTHOR : d.osongo@straj.com
* ORG    : STRAJ SOLUTIONS Inc
* Date   : 2026-12-23
*-----------------------------------------------------------------------------
    $PACKAGE SSI.V.SMS
    SUBROUTINE SSI.V.SMS.JMS.PUBLISH
*-----------------------------------------------------------------------------
* Description : AUTH.ROUTINE for FUNDS.TRANSFER. Enriches SMS alert details
*               and pushes JSON payload to JBoss JMS queue via CALLJ.
*-----------------------------------------------------------------------------
    $INSERT I_COMMON
    $INSERT I_EQUATE
    $INSERT I_F.FUNDS.TRANSFER
    $INSERT I_F.ACCOUNT
    $INSERT I_F.CUSTOMER

    GOSUB INITIALISE
    GOSUB PROCESS.ALERT

    RETURN

*-----------------------------------------------------------------------------
INITIALISE:
*-----------------------------------------------------------------------------
    FN.ACCOUNT = 'F.ACCOUNT'
    F.ACCOUNT  = ''
    CALL OPF(FN.ACCOUNT, F.ACCOUNT)

    FN.CUSTOMER = 'F.CUSTOMER'
    F.CUSTOMER  = ''
    CALL OPF(FN.CUSTOMER, F.CUSTOMER)

    FN.SL = '&SAVEDLISTS&'
    F.SL  = ''
    CALL OPF(FN.SL, F.SL)

    RETURN

*-----------------------------------------------------------------------------
PROCESS.ALERT:
*-----------------------------------------------------------------------------
    Y.FT.ID    = ID.NEW
    Y.DR.ACCT  = R.NEW(FT.DEBIT.ACCT.NO)
    Y.DR.CCY   = R.NEW(FT.DEBIT.CURRENCY)
    Y.DR.AMT   = R.NEW(FT.DEBIT.AMOUNT)
    Y.VAL.DATE = R.NEW(FT.DEBIT.VALUE.DATE)

    IF Y.DR.AMT EQ '' THEN
        Y.DR.AMT = R.NEW(FT.CREDIT.AMOUNT)
    END

    R.ACC = ''
    ERR.ACC = ''
    CALL F.READ(FN.ACCOUNT, Y.DR.ACCT, R.ACC, F.ACCOUNT, ERR.ACC)
    IF R.ACC EQ '' THEN RETURN

    Y.CUST.ID  = R.ACC<AC.CUSTOMER>
    Y.WORK.BAL = TRIM(FMT(R.ACC<AC.WORKING.BALANCE>, 'R2,#15'))

    R.CUS = ''
    ERR.CUS = ''
    CALL F.READ(FN.CUSTOMER, Y.CUST.ID, R.CUS, F.CUSTOMER, ERR.CUS)

    Y.MOBILE = R.CUS<EB.CUS.SMS.1, 1>
    Y.NAME   = R.CUS<EB.CUS.SHORT.NAME, 1>
    IF Y.MOBILE EQ '' THEN Y.MOBILE = '+254790080461'

    Y.MASK.ACC = Y.DR.ACCT[1,3] : '****' : Y.DR.ACCT[3]
    Y.MSG = 'Dear ' : Y.NAME : ', Acct ' : Y.MASK.ACC : ' DEBITED with ' : Y.DR.CCY : ' ' : Y.DR.AMT : ' on ' : Y.VAL.DATE : '. Ref: ' : Y.FT.ID : '. Avail Bal: ' : Y.DR.CCY : ' ' : Y.WORK.BAL

    * Build clean JSON payload
    Y.JSON  = '{"eventId":"' : Y.FT.ID : '",'
    Y.JSON := '"to":"' : Y.MOBILE : '",'
    Y.JSON := '"account":"' : Y.MASK.ACC : '",'
    Y.JSON := '"currency":"' : Y.DR.CCY : '",'
    Y.JSON := '"amount":"' : Y.DR.AMT : '",'
    Y.JSON := '"balance":"' : Y.WORK.BAL : '",'
    Y.JSON := '"message":"' : Y.MSG : '"}'

    * Invoke Java JMS Producer via CALLJ
    Y.CLASS   = 'com.bank.t24.sms.T24SmsJmsProducer'
    Y.METHOD  = 'publishSmsAlert'
    Y.RET     = ''
    Y.SYS.ERR = 'NONE'

    CALLJ Y.CLASS, Y.METHOD, Y.JSON SETTING Y.RET ON ERROR
        Y.SYS.ERR = 'CALLJ SYSTEM ERROR: ' : SYSTEM(0)
    END

    Y.LOG = 'FT=' : Y.FT.ID : ' | SYS.ERR=' : Y.SYS.ERR : ' | JAVA.RET=' : Y.RET : ' | JSON=' : Y.JSON
    WRITE Y.LOG TO F.SL, 'SMS_DEBUG.txt'

    RETURN
END
