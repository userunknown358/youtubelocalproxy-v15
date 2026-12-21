(function () {
  var prepared = null, preparedId = "";
  window.solve = function (callId, playerId, type, challenge) {
    try {
      var input = { requests: [{ type: type, challenges: [challenge] }] };
      if (preparedId === playerId) {
        input.type = "preprocessed";
        input.preprocessed_player = prepared;
      } else {
        input.type = "player";
        input.player = NBridge.player(playerId);
        input.output_preprocessed = true;
      }
      var out = (jsc.default || jsc)(input);
      if (out.type !== "result") throw new Error(out.error);
      if (out.preprocessed_player) { prepared = out.preprocessed_player; preparedId = playerId; }
      var answer = out.responses[0];
      if (answer.type !== "result") throw new Error(answer.error);
      NBridge.done(callId, String(answer.data[challenge]), "");
    } catch (e) {
      NBridge.done(callId, "", String(e && e.message ? e.message : e).slice(0, 300));
    }
  };
  NBridge.ready();
})();
