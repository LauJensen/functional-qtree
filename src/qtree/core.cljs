(ns qtree.core
  (:require
   [clojure.walk :as w]))

;; Minimum cell size
(def _Q_MINIMUM_SIZE 50)

;; For visual feedback
(def quadInst (atom nil))

(def config (atom {:canvas nil :ctx nil}))

;; CANVAS UTILS

(defn resize-canvas!
  [ canvas ]
  (let [rect (.getBoundingClientRect canvas)
        dpr  (or js/window.devicePixelRatio 1)
        w    (* (.-width rect)  dpr)
        h    (* (.-height rect) dpr)]
    (when (or (not= (.-width canvas) w)
              (not= (.-height canvas) h))
      (set! (.-width canvas) w)
      (set! (.-height canvas) h))))

(defn draw
  [ clear? tree color ]
  (let [[x1 y1 x2 y2] (:bounds tree)
        {:keys [canvas ctx]} @config
        w      (.-width canvas)
        h      (.-height canvas)
        rw     (- x2 x1)
        rh     (- y2 y1)]
    (when clear?
       (.clearRect ctx 0 0 w h))
    (set! (.-lineWidth ctx) 1)
    (set! (.-strokeStyle ctx) color)
    (.strokeRect ctx x1 y1 rw rh)))

(defn hash-str
  " Standard 32bit hash: [..].map((% << 5) - h + ch(idx) "
  [ s ]
  (reduce #(-> (bit-shift-left %1 5)
               (- %1)
               (+ (.charCodeAt %2 0))
               (bit-or 0))
          0 s))

(defn get-tree-color
  [ {c :center} ]
  (let [hash (bit-and (hash-str (str c)) 0xffffff)
        hex  (.toString hash 16)]
    (str "#" (apply str (repeat (- 6 (count hex)) "0")) hex)))

(defn draw-all
  [ tree ]
  (draw (:root? tree)
        tree
        (get-tree-color tree))
  (when-let [children (:children tree)]
    (doseq [c children]
      (draw-all c))))

(add-watch quadInst :updateQuads
           (fn [_ _ _ t]
             (draw-all t)))

;; QUAD TREE

(defn half
  " Halfway point between c2 and c1 "
  [c2 c1]
  (+ c1 (/ (- c2 c1) 2)))

(defn qtree
  "Instantiates a leaf node"
  [[x1 y1 x2 y2]]
  {:bounds [x1 y1 x2 y2]
   :center (mapv #(js/Math.floor %) [(half x2 x1)
                                     (half y2 y1)])
   :width  (- x2 x1)
   :root?  false
   :mesh   nil})

(defn subdivide
  " Attaches 4 :children to the tree "
  [ {:keys [bounds] :as tree} ]
  (let [[x1 y1 x2 y2] bounds
        top-left      [x1           y1           (half x2 x1) (half y2 y1)]
        top-right     [(half x2 x1) y1           x2           (half y2 y1)]
        bottom-left   [x1           (half y2 y1) (half x2 x1) y2]
        bottom-right  [(half x2 x1) (half y2 y1) x2           y2]]
    (->> (mapv qtree [top-left    top-right
                      bottom-left bottom-right])
         (assoc tree :children))))

(defn distance
  [[x1 y1] [x2 y2]]
  (js/Math.sqrt
   (+ (js/Math.pow (- x2 x1) 2)
      (js/Math.pow (- y2 y1) 2))))

(defn too-close?
  " Determines if the camera is closer than halfway to
    the edge of a node "
  [ node camera ]
  (< (distance camera (:center node))
     (:width node)))

(defn split?
  [ node camera ]
  (and (too-close? node camera)
       (> (:width node) _Q_MINIMUM_SIZE)))

(defn update-from-camera-pos
  [ x y ]
  (swap! quadInst
         #(w/prewalk
           (fn [n]
             (if (and (map? n) (split? n [x y]))
               (subdivide n)
               n))
           %)))

(defn camera-move-event
  [ canvas e ]
  (let [rect   (.getBoundingClientRect canvas)
        dpr    (or js/window.devicePixelRatio 1)
        x      (* (- (.-clientX e) (.-left rect)) dpr)
        y      (* (- (.-clientY e) (.-top rect))  dpr)]
    (update-from-camera-pos x y)))

(defn main
  [ canvas-id ]
  (let [canvas (.getElementById js/document canvas-id)]
    (swap! config assoc
           :canvas canvas
           :ctx    (.getContext canvas "2d"))
    (resize-canvas! canvas)
    (.addEventListener canvas
                       "mousemove"
                       (partial camera-move-event canvas))
    (reset! quadInst (-> (qtree [0 0 (.-width canvas) (.-height canvas)])
                         (assoc :root? true)))))

(set! (.-onload js/document) (main "quadtree"))
