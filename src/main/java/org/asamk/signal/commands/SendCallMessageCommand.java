package org.asamk.signal.commands;

import net.sourceforge.argparse4j.impl.Arguments;
import net.sourceforge.argparse4j.inf.Namespace;
import net.sourceforge.argparse4j.inf.Subparser;

import org.asamk.signal.commands.exceptions.CommandException;
import org.asamk.signal.commands.exceptions.UnexpectedErrorException;
import org.asamk.signal.commands.exceptions.UserErrorException;
import org.asamk.signal.manager.Manager;
import org.asamk.signal.manager.api.UnregisteredRecipientException;
import org.asamk.signal.output.OutputWriter;
import org.asamk.signal.util.CommandUtil;

import java.io.IOException;
import java.util.List;

import static org.asamk.signal.util.SendMessageResultUtils.outputResult;

public class SendCallMessageCommand implements JsonRpcLocalCommand {

    @Override
    public String getName() {
        return "sendCallMessage";
    }

    @Override
    public void attachToSubparser(final Subparser subparser) {
        subparser.help(
                "Send a call signaling message (offer, answer, ICE candidates, hangup, or busy) to a recipient.");
        subparser.addArgument("recipient")
                .required(true)
                .help("Specify the recipient's phone number or UUID.");
        subparser.addArgument("--call-id")
                .required(true)
                .type(Long.class)
                .help("Specify the unique call identifier (64-bit integer).");

        // Offer message options
        subparser.addArgument("--offer-opaque")
                .help("Base64-encoded opaque offer data (for initiating a call).");
        subparser.addArgument("--offer-type")
                .choices("AUDIO_CALL", "VIDEO_CALL")
                .setDefault("AUDIO_CALL")
                .help("Type of call offer: AUDIO_CALL or VIDEO_CALL.");

        // Answer message options
        subparser.addArgument("--answer-opaque")
                .help("Base64-encoded opaque answer data (for accepting a call).");

        // ICE candidates
        subparser.addArgument("--ice-opaque")
                .nargs("*")
                .help("Base64-encoded opaque ICE candidate data (can specify multiple).");

        // Hangup options
        subparser.addArgument("--hangup")
                .choices("NORMAL", "ACCEPTED", "DECLINED", "BUSY", "NEED_PERMISSION")
                .help("Send a hangup message with the specified type.");

        // Busy signal
        subparser.addArgument("--busy")
                .action(Arguments.storeTrue())
                .help("Send a busy signal.");
    }

    @Override
    public void handleCommand(
            final Namespace ns,
            final Manager m,
            final OutputWriter outputWriter
    ) throws CommandException {
        final var recipientString = ns.getString("recipient");
        final var callId = ns.getLong("call_id");
        final var offerOpaque = ns.getString("offer_opaque");
        final var offerType = ns.getString("offer_type");
        final var answerOpaque = ns.getString("answer_opaque");
        final var iceOpaque = ns.<String>getList("ice_opaque");
        final var hangupType = ns.getString("hangup");
        final var isBusy = Boolean.TRUE.equals(ns.getBoolean("busy"));

        // Validate that exactly one message type is specified
        int messageTypeCount = 0;
        if (offerOpaque != null && !offerOpaque.isEmpty()) messageTypeCount++;
        if (answerOpaque != null && !answerOpaque.isEmpty()) messageTypeCount++;
        if (iceOpaque != null && !iceOpaque.isEmpty()) messageTypeCount++;
        if (hangupType != null && !hangupType.isEmpty()) messageTypeCount++;
        if (isBusy) messageTypeCount++;

        if (messageTypeCount == 0) {
            throw new UserErrorException(
                    "Must specify one of: --offer-opaque, --answer-opaque, --ice-opaque, --hangup, or --busy");
        }
        if (messageTypeCount > 1) {
            throw new UserErrorException(
                    "Can only specify one message type at a time (offer, answer, ice, hangup, or busy)");
        }

        final var recipient = CommandUtil.getSingleRecipientIdentifier(recipientString, m.getSelfNumber());

        try {
            final var results = m.sendCallMessage(
                    recipient,
                    callId,
                    offerOpaque,
                    offerType,
                    answerOpaque,
                    iceOpaque,
                    hangupType,
                    isBusy);
            outputResult(outputWriter, results);
        } catch (IOException e) {
            throw new UnexpectedErrorException("Failed to send call message: " + e.getMessage() + " (" + e.getClass()
                    .getSimpleName() + ")", e);
        } catch (UnregisteredRecipientException e) {
            throw new UserErrorException("The user " + e.getSender().getIdentifier() + " is not registered.");
        }
    }
}
