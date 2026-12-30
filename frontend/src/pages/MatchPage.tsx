import { useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate, useParams } from 'react-router-dom';
import { useMatch } from '@/hooks/useMatch';
import { useMatchReplay } from '@/hooks/useMatchReplay';
import { useLayoutMode } from '@/hooks/useLayoutMode';
import { useAuthStore } from '@/stores/useAuthStore';
import { useToastStore } from '@/stores/useToastStore';
import { apiClient, errorMessage, isApiError } from '@/lib/api';
import { cn } from '@/lib/utils';
import { armyHex } from '@/types/game';
import { Button } from '@/components/ui/Button';
import { BottomSheet } from '@/components/ui/BottomSheet';
import { Spinner } from '@/components/ui/Spinner';
import { BoardSvg } from '@/components/game/BoardSvg';
import { BoardViewport } from '@/components/game/BoardViewport';
import { EndPhaseButton } from '@/components/game/EndPhaseButton';
import { MatchHud } from '@/components/game/MatchHud';
import { PlayerStrip } from '@/components/game/PlayerStrip';
import { AttackPanel, DeployPanel, MovePanel, OccupyPanel } from '@/components/game/ActionPanels';
import { ObjectiveCardsPanel } from '@/components/game/ObjectiveCardsPanel';
import { ActionLog } from '@/components/game/ActionLog';
import { MoveOverlay } from '@/components/game/MoveOverlay';
import { SidePopover } from '@/components/game/SidePopover';
import { ReplayPanel } from '@/components/game/ReplayPanel';
import { TurnBanner } from '@/components/game/TurnBanner';
import { CardNotice, type CardNews } from '@/components/game/CardNotice';
import { EndGameModal } from '@/components/game/EndGameModal';
import { TERRITORY_BY_KEY, matchCountries } from '@/components/game/map-data';
import type { TerritoryHighlight } from '@/components/game/TerritoryNode';
import type {
  AttackResponse,
  AttackResultDto,
  CountrySnapshot,
  ExchangeCardsResponse,
  GameStateSnapshot,
} from '@/types/api';

type PendingAction = 'deploy' | 'attack' | 'occupy' | 'move' | 'end-phase' | 'exchange';

interface AttackOutcome {
  result: AttackResultDto;
  /** Increases on every roll. */
  rollId: number;
  destroyedPlayerName: string | null;
}

const NOTICE_MS = 3500;

export default function MatchPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { matchId } = useParams<{ matchId: string }>();
  const viewerId = useAuthStore((s) => s.currentUser?.id);
  const toast = useToastStore((s) => s.push);
  const layout = useLayoutMode();

  const { data, error, isLoading, refetch, applySnapshot, refresh } = useMatch(matchId);
  // Everything below draws the match as it is on screen, which may still be catching up.
  const replay = useMatchReplay(data, viewerId);
  const snapshot = replay.view;

  /** Cell keys (see `map-data.ts`) of the selected source and target. */
  const [sourceKey, setSourceKey] = useState<string | null>(null);
  const [targetKey, setTargetKey] = useState<string | null>(null);
  /** ADD: how many armies go to the selected territory. */
  const [deployQty, setDeployQty] = useState(1);
  const [attackOutcome, setAttackOutcome] = useState<AttackOutcome | null>(null);
  const [pending, setPending] = useState<PendingAction | null>(null);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [logOpen, setLogOpen] = useState(false);
  const [endGameDismissed, setEndGameDismissed] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [cardNews, setCardNews] = useState<CardNews | null>(null);
  const pendingRef = useRef(false);
  const rollCounter = useRef(0);

  // Short-lived hint in the dock for taps that cannot do anything.
  useEffect(() => {
    if (!notice) return;
    const timer = window.setTimeout(() => setNotice(null), NOTICE_MS);
    return () => window.clearTimeout(timer);
  }, [notice]);

  // On a wide screen the two share the same corner of the board: one at a time.
  const openDrawer = useCallback(() => {
    setLogOpen(false);
    setDrawerOpen(true);
  }, []);
  const toggleLog = () => {
    setDrawerOpen(false);
    setLogOpen((open) => !open);
  };

  const clearSelection = useCallback(() => {
    setSourceKey(null);
    setTargetKey(null);
    setAttackOutcome(null);
  }, []);

  // ---------------------------------------------------------------- derived state

  const cellCountries = useMemo(
    () => matchCountries<CountrySnapshot>(snapshot?.countries ?? []),
    [snapshot?.countries],
  );
  const playerById = useMemo(
    () => new Map((snapshot?.players ?? []).map((p) => [p.userId, p])),
    [snapshot?.players],
  );

  const me = viewerId ? playerById.get(viewerId) : undefined;
  const isPlayer = !!me;
  const finished = snapshot?.status === 'FINISHED';
  const phase = snapshot?.currentPhase;
  const isMyTurn =
    !!snapshot && !finished && isPlayer && !me.eliminated && snapshot.currentTurnUserId === viewerId;
  const troopsToDeploy = snapshot?.troopsToDeploy ?? 0;
  const mustExchange = isMyTurn && !!snapshot?.mustExchange;

  /** The viewer just conquered a territory and has to say how many armies stay in it. */
  const conquest = isMyTurn ? snapshot?.pendingConquest : undefined;

  const source = sourceKey ? cellCountries.get(sourceKey) : undefined;
  const target = targetKey ? cellCountries.get(targetKey) : undefined;

  /** Continent bonuses the viewer still has to place: those troops only fit inside their continent. */
  const boundTroops = useMemo(
    () =>
      (snapshot?.continents ?? []).filter(
        (c) => c.ownerUserId === viewerId && (c.troopsPending ?? 0) > 0,
      ),
    [snapshot?.continents, viewerId],
  );
  /** How many of the troops to deploy can go on a territory of the given continent. */
  const deployableOn = useCallback(
    (continentCode: number) =>
      troopsToDeploy -
      boundTroops
        .filter((c) => c.code !== continentCode)
        .reduce((sum, c) => sum + (c.troopsPending ?? 0), 0),
    [troopsToDeploy, boundTroops],
  );

  /** Cells the selected source can act on: enemy neighbours (ATTACK) or own neighbours (MOVE). */
  const validTargets = useMemo(() => {
    const keys = new Set<string>();
    if (!isMyTurn || conquest || !source || source.troops < 2 || source.ownerUserId !== viewerId) return keys;
    if (phase !== 'ATTACK' && phase !== 'MOVE') return keys;
    for (const [cellKey, country] of cellCountries) {
      if (country === source || !(source.neighbors ?? []).includes(country.code)) continue;
      const mine = country.ownerUserId === viewerId;
      if (phase === 'ATTACK' ? !mine : mine) keys.add(cellKey);
    }
    return keys;
  }, [isMyTurn, conquest, source, phase, cellCountries, viewerId]);

  /** Cells where a tap does something right now. */
  const interactiveCells = useMemo(() => {
    const keys = new Set<string>(validTargets);
    if (!isMyTurn || conquest || pending) return keys;
    for (const [cellKey, country] of cellCountries) {
      if (country.ownerUserId !== viewerId) continue;
      if (
        phase === 'ADD'
          ? !mustExchange && deployableOn(country.continentCode) > 0
          : country.troops >= 2
      ) {
        keys.add(cellKey);
      }
    }
    return keys;
  }, [validTargets, isMyTurn, conquest, pending, cellCountries, viewerId, phase, mustExchange, deployableOn]);

  const highlights = useMemo(() => {
    const map = new Map<string, TerritoryHighlight>();
    if (conquest) {
      for (const [cellKey, country] of cellCountries) {
        if (country.code === conquest.srcCountryCode) map.set(cellKey, 'selected');
        else if (country.code === conquest.tgtCountryCode) map.set(cellKey, 'move-target');
        else map.set(cellKey, 'dimmed');
      }
      return map;
    }
    if (!isMyTurn || !sourceKey || !source) return map;
    // One army left after an attack: it is spent. The dice stay in the panel, but the board
    // goes back to normal, so it is clear that the turn goes on from another territory.
    if (phase === 'ATTACK' && source.troops < 2) return map;
    const targetKind: TerritoryHighlight = phase === 'ATTACK' ? 'attack-target' : 'move-target';
    for (const cellKey of cellCountries.keys()) {
      if (cellKey === sourceKey) map.set(cellKey, 'selected');
      else if (validTargets.has(cellKey)) map.set(cellKey, targetKind);
      else if (phase !== 'ADD') map.set(cellKey, 'dimmed');
    }
    return map;
  }, [isMyTurn, conquest, sourceKey, source, phase, cellCountries, validTargets]);

  const ownedCountryKeys = useMemo(
    () =>
      new Set(
        (snapshot?.countries ?? []).filter((c) => c.ownerUserId === viewerId).map((c) => c.key),
      ),
    [snapshot?.countries, viewerId],
  );

  /** Where the board opens: the middle of the viewer's territories. */
  const initialFocus = useMemo(() => {
    const cells = [...cellCountries.entries()]
      .filter(([, c]) => c.ownerUserId === viewerId)
      .map(([cellKey]) => TERRITORY_BY_KEY[cellKey].centroid);
    if (cells.length === 0) return null;
    return {
      x: cells.reduce((sum, p) => sum + p.x, 0) / cells.length,
      y: cells.reduce((sum, p) => sum + p.y, 0) / cells.length,
    };
  }, [cellCountries, viewerId]);

  // ---------------------------------------------------------------- moves of the others

  const shown = replay.replaying ? replay.step : null;
  /** The others are playing: the view stays with their last move until the next one. */
  const watched = isMyTurn || finished ? null : replay.step;
  const cellOf = (code: number | undefined): string | null =>
    code == null ? null : ([...cellCountries].find(([, c]) => c.code === code)?.[0] ?? null);
  const watching = !!watched;
  const watchedSource = cellOf(watched?.move.srcCountryCode);
  const watchedTarget = cellOf(watched?.move.tgtCountryCode);
  const follow = useMemo(
    () =>
      watching
        ? [watchedSource, watchedTarget]
            .filter((key): key is string => !!key)
            .map((key) => TERRITORY_BY_KEY[key].centroid)
        : null,
    [watching, watchedSource, watchedTarget],
  );

  // ---------------------------------------------------------------- reactions to the snapshot

  // A new phase or a new turn voids whatever was selected.
  const turnKey = snapshot ? `${snapshot.currentTurnUserId}|${snapshot.currentPhase}|${snapshot.status}` : '';
  useEffect(() => {
    clearSelection();
  }, [turnKey, clearSelection]);

  // Five cards in hand: open the cards with the explanation, once per occurrence.
  useEffect(() => {
    if (mustExchange) openDrawer();
  }, [mustExchange, openDrawer]);

  // The viewer's turn is over: say which card came, or that none did. What was already there
  // when the page opened is old news.
  const newsRound = useRef<number | null>(null);
  useEffect(() => {
    if (!data) return;
    const turnCard = data.lastTurnCard;
    const round = turnCard?.round ?? 0;
    if (turnCard && newsRound.current !== null && round > newsRound.current) {
      setCardNews({ ...turnCard, handSize: data.myCards?.length ?? 0, canExchange: !!data.canExchange });
    }
    newsRound.current = Math.max(round, newsRound.current ?? 0);
  }, [data]);
  const closeCardNews = useCallback(() => setCardNews(null), []);

  // A short buzz when the turn comes back to the viewer (phones).
  const wasMyTurn = useRef(false);
  useEffect(() => {
    if (isMyTurn && !wasMyTurn.current && typeof navigator.vibrate === 'function') {
      navigator.vibrate(60);
    }
    wasMyTurn.current = isMyTurn;
  }, [isMyTurn]);

  // ---------------------------------------------------------------- actions

  /** Runs one action at a time; a refused action shows the server's message. */
  const run = async <T,>(kind: PendingAction, action: () => Promise<T>): Promise<T | null> => {
    if (pendingRef.current) return null;
    pendingRef.current = true;
    setPending(kind);
    // What the last tap was refused for may not be true any more.
    setNotice(null);
    try {
      return await action();
    } catch (err) {
      // Lost connection: the interceptor already said so. 410: the refetch shows the lost-match screen.
      const silent = isApiError(err) && (err.code === 'NETWORK_ERROR' || err.httpStatus === 410);
      if (!silent) {
        toast({ variant: 'warning', title: errorMessage(err, t('match.errors.send_failed')) });
      }
      refresh();
      return null;
    } finally {
      pendingRef.current = false;
      setPending(null);
    }
  };

  const post = async <T,>(path: string, body?: unknown): Promise<T> => {
    const { data } = await apiClient.post<T>(`/matches/${matchId}/${path}`, body);
    return data;
  };

  const deploy = async (qty: number) => {
    if (!source) return;
    const next = await run('deploy', () =>
      post<GameStateSnapshot>('add-troops', { countryCode: source.code, qty }),
    );
    if (!next) return;
    applySnapshot(next);
    // All placed: the step is over. Not while cards can still be traded, that would lose the trade.
    if (next.currentPhase === 'ADD' && next.troopsToDeploy === 0 && !next.canExchange && !next.mustExchange) {
      await endPhase();
      return;
    }
    // Nothing left that fits this territory (the rest, if any, is bound to another continent).
    const elsewhere = (next.continents ?? [])
      .filter((c) => c.ownerUserId === viewerId && c.code !== source.continentCode)
      .reduce((sum, c) => sum + (c.troopsPending ?? 0), 0);
    if ((next.troopsToDeploy ?? 0) - elsewhere <= 0) clearSelection();
  };

  const attack = async () => {
    if (!source || !target) return;
    const defenderName = target.ownerUserId
      ? (playerById.get(target.ownerUserId)?.displayName ?? null)
      : null;
    const response = await run('attack', () =>
      post<AttackResponse>('attack', {
        srcCountryCode: source.code,
        tgtCountryCode: target.code,
      }),
    );
    if (!response) return;
    const inherited = (response.state.myCards?.length ?? 0) - (snapshot?.myCards?.length ?? 0);
    applySnapshot(response.state);
    if (response.result.playerDestroyed && inherited > 0) {
      toast({
        variant: 'success',
        title: t('match.cards_inherited', { count: inherited, name: defenderName ?? '…' }),
      });
    }
    rollCounter.current += 1;
    setAttackOutcome({
      result: response.result,
      rollId: rollCounter.current,
      destroyedPlayerName: response.result.playerDestroyed ? defenderName : null,
    });
  };

  const occupy = async (extra: number) => {
    if (!conquest) return;
    const next = await run('occupy', () => post<GameStateSnapshot>('occupy', { extra }));
    if (!next) return;
    applySnapshot(next);
    // The attack goes on from where the armies are: the new territory if they went there.
    const from = extra > 0 ? conquest.tgtCountryCode : conquest.srcCountryCode;
    const owners = new Map(next.countries.map((c) => [c.code, c.ownerUserId]));
    const canGoOn = next.countries.some(
      (c) => c.code === from && c.troops >= 2 && c.neighbors.some((n) => owners.get(n) !== viewerId),
    );
    const cell = [...cellCountries].find(([, c]) => c.code === from)?.[0];
    setSourceKey(canGoOn && cell ? cell : null);
    setTargetKey(null);
    setAttackOutcome(null);
  };

  const move = async (qty: number) => {
    if (!source || !target) return;
    const next = await run('move', () =>
      post<GameStateSnapshot>('move-troops', {
        srcCountryCode: source.code,
        tgtCountryCode: target.code,
        qty,
      }),
    );
    if (!next) return;
    applySnapshot(next);
    clearSelection();
  };

  const endPhase = async () => {
    const next = await run('end-phase', () => post<GameStateSnapshot>('end-phase'));
    if (!next) return;
    applySnapshot(next);
    clearSelection();
  };

  const exchange = async (cardCodes: number[]) => {
    const response = await run('exchange', () =>
      post<ExchangeCardsResponse>('exchange-cards', { cardCodes }),
    );
    if (!response) return;
    applySnapshot(response.state);
    toast({
      variant: 'success',
      title: t('match.exchange_done', { count: response.troopsAwarded }),
    });
    setDrawerOpen(false);
  };

  const closeAttack = () => {
    setTargetKey(null);
    setAttackOutcome(null);
    // Keep the source selected while it can still attack someone else.
    if (!source || source.troops < 2) setSourceKey(null);
  };

  const onTerritoryTap = (cellKey: string) => {
    if (!snapshot || !isMyTurn || pendingRef.current) return;
    const country = cellCountries.get(cellKey);
    if (!country) return;
    const mine = country.ownerUserId === viewerId;

    // The panel is asking how many armies stay in the conquered territory.
    if (conquest) return;

    if (phase === 'ADD') {
      if (mustExchange) {
        openDrawer();
      } else if (!mine) {
        setNotice(t('match.notice.deploy_own_only'));
      } else if (troopsToDeploy <= 0) {
        setNotice(t('match.notice.no_troops_left'));
      } else if (deployableOn(country.continentCode) <= 0) {
        setNotice(
          t('match.notice.bound_to_continent', {
            continents: boundTroops.map((c) => c.name).join(', '),
          }),
        );
      } else if (cellKey === sourceKey) {
        // Another tap on the same territory: one more.
        setDeployQty((qty) => Math.min(qty + 1, deployableOn(country.continentCode)));
      } else {
        setSourceKey(cellKey);
        setDeployQty(1);
      }
      return;
    }

    // ATTACK and MOVE: source first, then one of its highlighted neighbours.
    if (source && validTargets.has(cellKey)) {
      setTargetKey(cellKey);
      setAttackOutcome(null);
      return;
    }
    // The last attack spent its source: this tap starts over, as if nothing was selected.
    const spent = phase === 'ATTACK' && !!source && source.troops < 2;
    if (spent) clearSelection();
    if (mine) {
      if (cellKey === sourceKey) {
        clearSelection();
      } else if (country.troops < 2) {
        setNotice(
          t(phase === 'ATTACK' ? 'match.notice.attack_needs_two' : 'match.notice.move_needs_two'),
        );
      } else {
        setSourceKey(cellKey);
        setTargetKey(null);
        setAttackOutcome(null);
      }
      return;
    }
    setNotice(
      t(
        !source || spent
          ? 'match.notice.pick_own_first'
          : phase === 'ATTACK'
            ? 'match.notice.not_a_neighbor'
            : 'match.notice.move_own_only',
        { country: source?.name },
      ),
    );
  };

  // Same function identity on every render, so untouched territories do not re-render.
  const tapHandler = useRef(onTerritoryTap);
  tapHandler.current = onTerritoryTap;
  const handleTerritoryTap = useCallback((cellKey: string) => tapHandler.current(cellKey), []);

  // ---------------------------------------------------------------- screens without a board

  const goToLobby = () => navigate('/lobby');

  if (isApiError(error) && error.httpStatus === 410) {
    return (
      <FullScreenMessage
        testId="match-lost"
        message={t('match.lost')}
        action={<Button size="lg" onClick={goToLobby}>{t('match.back_to_lobby')}</Button>}
      />
    );
  }

  if (!snapshot) {
    if (isLoading || !error) {
      return (
        <div className="match-screen grid place-items-center bg-table-900">
          <Spinner size="lg" />
        </div>
      );
    }
    const gone = isApiError(error) && (error.httpStatus === 404 || error.httpStatus === 403);
    return (
      <FullScreenMessage
        testId="match-error"
        message={gone ? t('match.not_found') : t('match.load_error')}
        action={
          <div className="flex flex-wrap justify-center gap-2">
            {!gone && (
              <Button size="lg" variant="secondary" onClick={() => void refetch()}>
                {t('common.retry')}
              </Button>
            )}
            <Button size="lg" onClick={goToLobby}>
              {t('match.back_to_lobby')}
            </Button>
          </div>
        }
      />
    );
  }

  // ---------------------------------------------------------------- board screen

  const currentPlayer = playerById.get(snapshot.currentTurnUserId);
  const currentName = currentPlayer?.displayName ?? '…';
  const sourceColor = source?.ownerUserId ? playerById.get(source.ownerUserId)?.color : null;
  const targetColor = target?.ownerUserId ? playerById.get(target.ownerUserId)?.color : null;

  const endPhaseBlockedReason = !isMyTurn
    ? t('match.blocked.not_your_turn')
    : mustExchange
      ? t('match.blocked.must_exchange')
      : phase === 'ADD' && troopsToDeploy > 0
        ? t('match.blocked.troops_remaining', { count: troopsToDeploy })
        : conquest
          ? t('match.blocked.conquest_pending')
          : null;

  // Whose turn and which step just began; told again whenever one of them changes.
  const banner = isMyTurn
    ? {
        title: t(`match.banner.mine_${phase}`),
        detail:
          phase === 'ADD'
            ? t('match.banner.detail_ADD', { round: snapshot.round, count: troopsToDeploy })
            : t(`match.banner.detail_${phase}`),
      }
    : { title: t('match.banner.other', { name: currentName }), detail: t('match.round', { count: snapshot.round }) };
  const bannerKey = `${snapshot.round}|${snapshot.currentTurnUserId}|${isMyTurn ? phase : ''}`;

  const canAttackAgain =
    isMyTurn &&
    phase === 'ATTACK' &&
    !!source &&
    !!target &&
    source.ownerUserId === viewerId &&
    source.troops >= 2 &&
    target.ownerUserId !== viewerId;

  /** What to expect at the end of the viewer's turn. */
  const cardHint = snapshot.cardEarned
    ? t('match.hint.card_earned')
    : (snapshot.myCards?.length ?? 0) >= 5
      ? t('match.hint.card_hand_full')
      : t(phase === 'ATTACK' ? 'match.hint.card_to_earn' : 'match.hint.card_missed');
  /** A trade is possible but not mandatory: easy to miss, the cards are out of sight. */
  const canTrade = isMyTurn && phase === 'ADD' && !mustExchange && !!snapshot.canExchange;

  /** Text of the dock when no panel is open. */
  const hint = ((): string => {
    if (finished) {
      return t('match.hint.finished', { name: snapshot.winnerDisplayName ?? '—' });
    }
    if (!isPlayer) return t('match.hint.spectator', { name: currentName });
    if (me.eliminated) return t('match.hint.eliminated');
    if (!isMyTurn) return t('match.hint.waiting', { name: currentName });
    if (mustExchange) return t('match.blocked.must_exchange');
    if (phase === 'ADD') {
      if (troopsToDeploy > 0) {
        const base = canTrade
          ? t('match.hint.can_trade', { count: snapshot.exchangePrize ?? 0 })
          : t('match.hint.add', { count: troopsToDeploy });
        if (boundTroops.length === 0) return base;
        const bound = boundTroops
          .map((c) => t('match.hint.add_bound_item', { count: c.troopsPending ?? 0, continent: c.name }))
          .join(', ');
        return `${base} ${t('match.hint.add_bound', { list: bound })}`;
      }
      return snapshot.round <= 1 ? t('match.hint.add_done_first_round') : t('match.hint.add_done');
    }
    if (phase === 'ATTACK') {
      if (!source) return `${cardHint} ${t('match.hint.attack')}`;
      return validTargets.size > 0
        ? t('match.hint.attack_pick_target', { country: source.name })
        : t('match.hint.attack_no_targets', { country: source.name });
    }
    if (!source) return `${cardHint} ${t('match.hint.move')}`;
    return validTargets.size > 0
      ? t('match.hint.move_pick_target', { country: source.name })
      : t('match.hint.move_no_targets', { country: source.name });
  })();

  const conquestSource = snapshot.countries.find((c) => c.code === conquest?.srcCountryCode);
  const conquestTarget = snapshot.countries.find((c) => c.code === conquest?.tgtCountryCode);
  const sourceDeployable = source ? deployableOn(source.continentCode) : 0;
  const deployPanel = isMyTurn && phase === 'ADD' && source && !mustExchange && sourceDeployable > 0 ? (
    <DeployPanel
      country={source}
      color={sourceColor}
      available={sourceDeployable}
      qty={deployQty}
      onQty={setDeployQty}
      compact={layout === 'desktop'}
      pending={pending === 'deploy'}
      onConfirm={(qty) => void deploy(qty)}
      onCancel={clearSelection}
    />
  ) : null;
  // With a mouse and a big screen the amount is chosen next to the territory; on a phone it
  // stays in the dock, at the reach of the thumb and off the map.
  const floatsDeploy = layout === 'desktop' && !!deployPanel;
  const panel = !isMyTurn ? null : deployPanel ? (
    floatsDeploy ? null : deployPanel
  ) : conquest && conquestSource && conquestTarget ? (
    <OccupyPanel
      source={conquestSource}
      target={conquestTarget}
      color={me.color}
      maxExtra={conquest.maxExtra}
      result={attackOutcome?.result ?? null}
      rollId={attackOutcome?.rollId ?? 0}
      destroyedPlayerName={attackOutcome?.destroyedPlayerName ?? null}
      pending={pending === 'occupy'}
      onChoose={(extra) => void occupy(extra)}
    />
  ) : phase === 'ATTACK' && source && target ? (
    <AttackPanel
      source={source}
      target={target}
      sourceColor={sourceColor}
      targetColor={targetColor}
      result={attackOutcome?.result ?? null}
      rollId={attackOutcome?.rollId ?? 0}
      canAttack={canAttackAgain}
      destroyedPlayerName={attackOutcome?.destroyedPlayerName ?? null}
      pending={pending === 'attack'}
      onAttack={() => void attack()}
      onClose={closeAttack}
    />
  ) : phase === 'MOVE' && source && target ? (
    <MovePanel
      source={source}
      target={target}
      color={sourceColor}
      pending={pending === 'move'}
      onConfirm={(qty) => void move(qty)}
      onCancel={() => setTargetKey(null)}
    />
  ) : null;

  const dockContent = (
    <>
      {(replay.step && !isMyTurn && !finished ? (
        <ReplayPanel
          step={replay.step}
          countries={snapshot.countries}
          players={snapshot.players}
          viewerId={viewerId}
          speed={replay.speed}
          onSpeed={replay.cycleSpeed}
          onSkip={replay.skip}
        />
      ) : (
        panel
      )) ?? (
        <div className="flex min-h-[2.75rem] flex-wrap items-center justify-between gap-2">
          <p
            data-testid="dock-hint"
            aria-live="polite"
            className={cn(
              'min-w-0 flex-1 basis-40 text-sm',
              notice ? 'font-medium text-army-yellow' : isMyTurn ? 'text-army-white' : 'text-table-200',
            )}
          >
            {notice ?? hint}
          </p>
          {replay.skipping && (
            <Button variant="secondary" className="shrink-0" onClick={replay.resume} data-testid="replay-resume">
              {t('match.replay.resume')}
            </Button>
          )}
          {(mustExchange || canTrade) && (
            <Button className="shrink-0" onClick={openDrawer} data-testid="dock-exchange">
              {t(mustExchange ? 'match.open_cards' : 'match.trade_cards')}
            </Button>
          )}
          {isMyTurn && source && !mustExchange && !floatsDeploy && (
            <Button
              variant="secondary"
              className="shrink-0"
              data-testid="selection-clear"
              onClick={clearSelection}
            >
              {t('common.cancel')}
            </Button>
          )}
          {finished && (
            <div className="flex flex-wrap gap-2">
              {endGameDismissed && (
                <Button variant="secondary" onClick={() => setEndGameDismissed(false)}>
                  {t('match.view_result')}
                </Button>
              )}
              <Button onClick={goToLobby}>{t('match.back_to_lobby')}</Button>
            </div>
          )}
        </div>
      )}
    </>
  );
  const dock = (
    <div data-testid="dock" className="shrink-0 border-t border-table-700 bg-table-950 px-3 py-2">
      {layout === 'desktop' ? (
        // Centred under the board, with the button of the turn next to what it says.
        <div className="mx-auto flex max-w-3xl items-center gap-4">
          <div className="min-w-0 flex-1">{dockContent}</div>
          {isMyTurn && phase && (
            <EndPhaseButton
              phase={phase}
              round={snapshot.round}
              size="lg"
              quiet={!!panel}
              blockedReason={endPhaseBlockedReason}
              loading={pending === 'end-phase'}
              busy={pending !== null}
              onEndPhase={() => void endPhase()}
              onBlocked={setNotice}
            />
          )}
        </div>
      ) : (
        dockContent
      )}
    </div>
  );

  const objectiveCards = isPlayer ? (
    <ObjectiveCardsPanel
      objective={snapshot.myObjective}
      victoryFromRound={snapshot.round < snapshot.firstVictoryRound ? snapshot.firstVictoryRound : null}
      cards={snapshot.myCards ?? []}
      ownedCountryKeys={ownedCountryKeys}
      mustExchange={mustExchange}
      canExchange={!!snapshot.canExchange}
      exchangePrize={snapshot.exchangePrize}
      exchangeAllowedNow={isMyTurn && phase === 'ADD'}
      pending={pending === 'exchange'}
      onExchange={(codes) => void exchange(codes)}
    />
  ) : null;

  const players = (orientation: 'row' | 'column') => (
    <PlayerStrip
      players={snapshot.players}
      currentTurnUserId={snapshot.currentTurnUserId}
      viewerId={viewerId}
      orientation={orientation}
    />
  );

  return (
    <div className="match-screen flex flex-col bg-table-900 text-army-white" data-layout={layout}>
      <MatchHud
        snapshot={snapshot}
        currentPlayer={currentPlayer}
        isPlayer={isPlayer}
        isMyTurn={isMyTurn}
        compact={layout === 'portrait'}
        endPhaseBlockedReason={endPhaseBlockedReason}
        endingPhase={pending === 'end-phase'}
        busy={pending !== null}
        onEndPhase={() => void endPhase()}
        onEndPhaseBlocked={setNotice}
        onBack={goToLobby}
        hideEndPhase={layout === 'desktop'}
        onToggleDrawer={() => (drawerOpen ? setDrawerOpen(false) : openDrawer())}
        drawerOpen={drawerOpen}
        onToggleLog={layout === 'desktop' ? toggleLog : undefined}
        logOpen={logOpen}
        drawerAlert={mustExchange}
      />
      {layout === 'desktop' && players('row')}

      <div className="flex min-h-0 flex-1">
        <div className="relative flex min-w-0 flex-1 flex-col">
          {!finished && (
            <TurnBanner announceKey={bannerKey} title={banner.title} detail={banner.detail} mine={isMyTurn} color={me?.color} />
          )}
          {cardNews && !finished && <CardNotice news={cardNews} onClose={closeCardNews} />}
          {/*
            Remounted per layout so the default zoom follows the new shape of the screen.
            On a phone held upright the board takes everything under the header: the players,
            the dock and the log lie over it, see-through, instead of taking room from it.
          */}
          <BoardViewport
            key={layout}
            initialFocus={initialFocus}
            follow={follow}
            startWhole={layout === 'short'}
            floating={
              floatsDeploy && sourceKey
                ? { point: TERRITORY_BY_KEY[sourceKey].centroid, content: deployPanel }
                : null
            }
            top={
              layout === 'portrait' ? <div className="[&>*]:bg-table-900/80">{players('row')}</div> : undefined
            }
            bottom={
              layout === 'portrait' ? (
                <div className="[&>*]:bg-table-950/95">
                  {dock}
                  <ActionLog entries={snapshot.log ?? []} variant="collapsible" />
                </div>
              ) : undefined
            }
          >
            <BoardSvg
              cellCountries={cellCountries}
              continents={snapshot.continents}
              players={snapshot.players}
              viewerId={viewerId}
              highlights={highlights}
              interactiveCells={interactiveCells}
              onTerritoryTap={handleTerritoryTap}
            />
            {shown && (
              <MoveOverlay
                step={shown}
                sourceKey={watchedSource}
                targetKey={watchedTarget}
                color={armyHex(playerById.get(shown.move.userId)?.color)}
              />
            )}
          </BoardViewport>
          {layout === 'desktop' && drawerOpen && objectiveCards && (
            <SidePopover testId="drawer" title={t('match.drawer_title')} onClose={() => setDrawerOpen(false)}>
              {objectiveCards}
            </SidePopover>
          )}
          {layout === 'desktop' && logOpen && (
            <SidePopover testId="log-panel" title={t('match.log_title')} onClose={() => setLogOpen(false)}>
              <ActionLog entries={snapshot.log ?? []} variant="plain" />
            </SidePopover>
          )}
          {layout === 'desktop' && dock}
        </div>

        {layout === 'short' && (
          <aside className="flex w-64 shrink-0 flex-col overflow-y-auto border-l border-table-700 bg-table-900">
            {dock}
            {players('column')}
            <ActionLog entries={snapshot.log ?? []} variant="full" />
          </aside>
        )}
      </div>

      {layout !== 'desktop' && (
        <BottomSheet
          open={drawerOpen && isPlayer}
          onClose={() => setDrawerOpen(false)}
          title={t('match.drawer_title')}
          testId="drawer"
        >
          {objectiveCards}
        </BottomSheet>
      )}

      <EndGameModal
        open={finished && !endGameDismissed}
        winnerName={snapshot.winnerDisplayName}
        winnerObjective={snapshot.winnerObjective}
        viewerWon={!!viewerId && snapshot.winnerUserId === viewerId}
        onViewFinalMap={() => setEndGameDismissed(true)}
        onBackToLobby={goToLobby}
      />
    </div>
  );
}

function FullScreenMessage({
  testId,
  message,
  action,
}: {
  testId: string;
  message: string;
  action: ReactNode;
}) {
  return (
    <div
      data-testid={testId}
      className="match-screen grid place-items-center bg-table-900 p-6 text-center"
    >
      <div className="max-w-sm space-y-5">
        <p className="text-lg text-army-white">{message}</p>
        {action}
      </div>
    </div>
  );
}
