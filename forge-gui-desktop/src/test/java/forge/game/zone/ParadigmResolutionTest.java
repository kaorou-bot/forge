package forge.game.zone;

import forge.ai.AITest;
import forge.ai.ComputerUtil;
import forge.ai.PlayerControllerAi;
import forge.game.Game;
import forge.game.GameEntity;
import forge.game.card.Card;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.player.DelayedReveal;
import forge.game.player.PlayerActionConfirmMode;
import forge.game.spellability.SpellAbility;
import forge.game.trigger.WrappedAbility;
import forge.util.collect.FCollectionView;
import java.util.List;
import java.util.Map;
import org.testng.Assert;
import org.testng.annotations.Test;

public class ParadigmResolutionTest extends AITest {
    @Test
    public void movingItselfToExileDoesNotAbortTheRemainingSpellInstructions() {
        Game game = initAndCreateGame();
        Player caster = game.getPhaseHandler().getPlayerTurn();
        Player opponent = caster.getSingleOpponent();
        caster.dangerouslySetController(new PlayerControllerAi(game, caster, caster.getLobbyPlayer()) {
            @Override
            public boolean confirmTrigger(WrappedAbility trigger) { return true; }

            @Override
            public boolean confirmAction(SpellAbility sa, PlayerActionConfirmMode mode, String message,
                                         List<String> options, Card card, Map<String, Object> params) { return true; }

            @Override
            public <T extends GameEntity> T chooseSingleEntityForEffect(FCollectionView<T> options, DelayedReveal reveal,
                    SpellAbility sa, String title, boolean optional, Player related, Map<String, Object> params) {
                return options.getFirst();
            }

            @Override
            public boolean playSaFromPlayEffect(SpellAbility sa) {
                Assert.assertTrue(sa.getHostCard().isInZone(ZoneType.Exile));
                sa.setActivatingPlayer(caster);
                sa.getTargets().add(caster);
                return ComputerUtil.playStack(sa, caster, game);
            }
        });
        caster.setLife(20, null);
        for (int i = 0; i < 4; i++) {
            addCardToZone("Swamp", caster, ZoneType.Library);
        }
        Card card = addCardToZone("Decorum Dissertation", caster, ZoneType.Hand);
        SpellAbility spell = card.getFirstSpellAbility();
        spell.setActivatingPlayer(caster);
        spell.getTargets().add(caster);
        game.getAction().moveToStack(card, spell);
        game.getStack().add(spell);
        game.getStack().resolveStack();
        Assert.assertEquals(caster.getLife(), 18);
        Assert.assertEquals(caster.getCardsIn(ZoneType.Hand).size(), 2);
        Assert.assertEquals(caster.getCardsIn(ZoneType.Exile).size(), 1);
        Assert.assertEquals(caster.getCardsIn(ZoneType.Command).size(), 1);
        for (Player active : new Player[]{opponent, caster}) {
            game.getPhaseHandler().devModeSet(PhaseType.DRAW, active, false, active == caster ? 3 : 2);
            game.getPhaseHandler().devAdvanceToPhase(PhaseType.MAIN1);
            game.getTriggerHandler().runWaitingTriggers();
            game.getStack().addAllTriggeredAbilitiesToStack();
            Assert.assertEquals(game.getStack().size(), active == caster ? 1 : 0);
        }
        game.getStack().resolveStack(); // accept the trigger; the copy is cast, not simply resolved
        Assert.assertEquals(game.getStack().size(), 1);
        Assert.assertNotEquals(game.getStack().peekAbility().getHostCard().getId(), card.getId());
        game.getStack().resolveStack();
        Assert.assertEquals(caster.getLife(), 16);
        Assert.assertEquals(caster.getCardsIn(ZoneType.Hand).size(), 4);
        Assert.assertEquals(caster.getCardsIn(ZoneType.Command).size(), 1);
    }
}
